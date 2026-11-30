import { GITHUB_API, REPO } from "./config.js";
import { $, DAY, ago, el, number, skeletons } from "./dom.js";
import { githubJson } from "./github-api.js";

const REPO_URL = "https://github.com/" + REPO;
const PER_PAGE = 100;
const MAX_EVENT_PAGES = 3;
const EVENT_KINDS = { WatchEvent: "star", ForkEvent: "fork" };
const WEEKS = 12;
const WEEK = 7 * DAY;
const RECENT = 10;
const CACHE_KEY = "ats-feedback-github-v2";
const CACHE_TTL = 5 * 60000;
const axisFormat = new Intl.DateTimeFormat("pt-BR", { day: "2-digit", month: "2-digit" });

let loadedAt = 0;

export const githubLoadedAt = () => loadedAt;

function cached() {
	try {
		const entry = JSON.parse(sessionStorage.getItem(CACHE_KEY));
		return entry && Date.now() - entry.at < CACHE_TTL ? entry : null;
	} catch {
		return null;
	}
}

async function fetchActivity() {
	const activity = [];
	for (let page = 1; page <= MAX_EVENT_PAGES; page++) {
		const { body } = await githubJson(`${GITHUB_API}/events?per_page=${PER_PAGE}&page=${page}`);
		activity.push(...body.filter((event) => EVENT_KINDS[event.type]).map((event) => ({
			kind: EVENT_KINDS[event.type], at: event.created_at, login: event.actor.login,
			avatar: event.actor.avatar_url, url: "https://github.com/" + event.actor.login,
		})));
		if (body.length < PER_PAGE) break;
	}
	return activity;
}

export async function loadGithub(force = false) {
	$("ghMsg").textContent = "";
	const hit = !force && cached();
	if (hit) {
		loadedAt = hit.at;
		render(hit);
		return;
	}
	if (!loadedAt) {
		$("ghStats").replaceChildren(...skeletons(4, "card stat loading"));
		$("ghWeeks").replaceChildren(el("div", { class: "skeleton" }));
	}
	try {
		const { body: repo } = await githubJson(GITHUB_API);
		const activity = await fetchActivity();
		const entry = { at: Date.now(), repo, activity };
		try { sessionStorage.setItem(CACHE_KEY, JSON.stringify(entry)); } catch { /* sem storage */ }
		loadedAt = entry.at;
		render(entry);
	} catch (error) {
		if (!loadedAt) $("ghStats").replaceChildren();
		if (!loadedAt) $("ghGrid").hidden = true;
		$("ghMsg").textContent = "Não foi possível carregar o GitHub: " + error.message;
	}
}

function render({ repo, activity }) {
	$("ghGrid").hidden = false;
	const stars = activity.filter((event) => event.kind === "star");
	const since = (days) => stars.filter((star) => Date.now() - new Date(star.at).getTime() < days * DAY).length;
	const starsSub = el("div", { class: "s" }, el("b", { text: "+" + since(7) }), " em 7 dias · ", el("b", { text: "+" + since(30) }), " em 30 dias");

	const link = (path, label, value, sub) => el("a", { class: "card stat", href: REPO_URL + path, target: "_blank", rel: "noreferrer" },
		el("div", { class: "l" }, el("span", { text: label }), el("span", { "aria-hidden": "true", text: "↗" })),
		el("div", { class: "n", text: number(value) }), sub);

	$("ghHead").replaceChildren(
		el("a", { href: REPO_URL, target: "_blank", rel: "noreferrer", text: repo.full_name }),
		el("p", { text: [repo.description, "último push " + ago(repo.pushed_at)].filter(Boolean).join(" · ") }));

	$("ghStats").replaceChildren(
		link("/stargazers", "Estrelas", repo.stargazers_count, starsSub),
		link("/forks", "Forks", repo.forks_count, el("div", { class: "s", text: "cópias do repositório" })),
		link("/watchers", "Watching", repo.subscribers_count, el("div", { class: "s", text: "acompanham as notificações" })),
		link("/issues", "Issues e PRs abertos", repo.open_issues_count, el("div", { class: "s", text: "criado " + ago(repo.created_at) })),
	);

	renderWeeks(stars);
	$("ghRecent").replaceChildren(...activity.slice(0, RECENT).map((event) =>
		el("li", {}, el("a", { href: event.url, target: "_blank", rel: "noreferrer" },
			el("img", { src: event.avatar + "&s=56", alt: "", loading: "lazy" }),
			el("span", { text: event.login }),
			el("span", { class: "badge " + (event.kind === "star" ? "star" : "plain"), text: event.kind === "star" ? "★ estrela" : "fork" }),
			el("time", { class: "t", datetime: event.at, text: ago(event.at) })))));
	if (!activity.length) $("ghRecent").replaceChildren(el("li", { class: "empty-line", text: "Nenhuma estrela ou fork nos últimos 90 dias." }));
}

function weekStart(time) {
	const date = new Date(time);
	date.setHours(0, 0, 0, 0);
	date.setDate(date.getDate() - ((date.getDay() + 6) % 7));
	return date.getTime();
}

function renderWeeks(stars) {
	const current = weekStart(Date.now());
	const starts = Array.from({ length: WEEKS }, (_, i) => current - (WEEKS - 1 - i) * WEEK);
	const counts = starts.map(() => 0);
	stars.forEach((star) => {
		const index = starts.indexOf(weekStart(new Date(star.at).getTime()));
		if (index !== -1) counts[index]++;
	});
	const max = Math.max(1, ...counts);
	const peak = counts.indexOf(Math.max(...counts));
	const total = counts.reduce((sum, n) => sum + n, 0);

	$("ghWeeksSub").textContent = total + " nas últimas " + WEEKS + " semanas (segunda a domingo)";

	const bars = el("div", { class: "weeks", role: "img", "aria-label": `Estrelas por semana nas últimas ${WEEKS} semanas, total ${total}` },
		...counts.map((n, i) => {
			const bar = el("b");
			bar.style.height = (n / max) * 100 + "%";
			const classes = ["week", n ? "" : "zero", i === peak && n ? "peak" : "", i === WEEKS - 1 ? "last" : ""].filter(Boolean).join(" ");
			return el("div", { class: classes, title: `Semana de ${axisFormat.format(starts[i])}: ${n} estrela${n === 1 ? "" : "s"}` },
				el("span", { class: "v", text: String(n) }), bar);
		}));
	const axis = el("div", { class: "axis", "aria-hidden": "true" },
		...starts.map((start, i) => el("span", { text: i % 2 === (WEEKS - 1) % 2 ? axisFormat.format(start) : "" })));
	$("ghWeeks").replaceChildren(bars, axis);
}
