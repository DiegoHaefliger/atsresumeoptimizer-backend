import { BUCKET, db } from "./config.js";
import {
	$, DAY, ago, dayLabel, debounce, decimal, el, fullDate, highlight, skeletons, starsNode, storage, toast,
} from "./dom.js";
import { isUnread, markRead, onReadChange } from "./read-state.js";
import { openViewer } from "./viewer.js";

const FILTERS_KEY = "ats-feedback-filters";
const LONG_TEXT = 320;
const SEARCH_DELAY = 150;
const SIGNED_URL_TTL = 3600;
const REPLY_SUBJECT = "Sua avaliação do ATS Resume Optimizer";
const TOGGLES = ["unread", "text", "shots", "contact"];
const DEFAULT_FILTERS = {
	q: "", rating: "", period: "0", version: "", sort: "new", unread: false, text: false, shots: false, contact: false,
};
const SELECTS = { rating: "fRating", period: "fPeriod", version: "fVersion", sort: "fSort" };
const SORTS = {
	new: (a, b) => b.time - a.time,
	old: (a, b) => a.time - b.time,
	high: (a, b) => b.rating - a.rating || b.time - a.time,
	low: (a, b) => a.rating - b.rating || b.time - a.time,
};

let rows = [];
let loadedAt = 0;
const changeListeners = [];
const filters = { ...DEFAULT_FILTERS, ...storage.get(FILTERS_KEY, {}) };

export const feedbackRows = () => rows;
export const onFeedbackChange = (listener) => changeListeners.push(listener);
const query = () => filters.q.trim().toLowerCase();

function saveFilters() {
	storage.set(FILTERS_KEY, { ...filters, q: "" });
}

function setFilter(changes) {
	Object.assign(filters, changes);
	saveFilters();
	syncControls();
	render();
}

function syncControls() {
	Object.entries(SELECTS).forEach(([key, id]) => { $(id).value = filters[key]; });
	if ($("q").value !== filters.q) $("q").value = filters.q;
	TOGGLES.forEach((key) => document.querySelector(`[data-toggle="${key}"]`).setAttribute("aria-pressed", String(filters[key])));
	document.querySelectorAll(".bar").forEach((bar) =>
		bar.setAttribute("aria-pressed", String(filters.rating === "eq:" + bar.dataset.star)));
}

function hasActiveFilters() {
	return Object.keys(DEFAULT_FILTERS).some((key) => key !== "sort" && filters[key] !== DEFAULT_FILTERS[key]);
}

function matchesRating(rating) {
	if (!filters.rating) return true;
	const [op, raw] = filters.rating.split(":");
	const value = Number(raw);
	return op === "eq" ? rating === value : op === "gte" ? rating >= value : rating <= value;
}

function filtered() {
	const period = Number(filters.period);
	const q = query();
	return rows.filter((row) =>
		matchesRating(row.rating)
		&& (!period || Date.now() - row.time <= period * DAY)
		&& (!filters.version || row.app_version === filters.version)
		&& (!filters.unread || isUnread(row))
		&& (!filters.text || row.message)
		&& (!filters.shots || row.screenshots.length)
		&& (!filters.contact || row.contact)
		&& (!q || [row.message, row.contact, row.app_version].join(" ").toLowerCase().includes(q)),
	).sort(SORTS[filters.sort]);
}

/* ---------- carga ---------- */
export async function loadFeedback() {
	$("appMsg").textContent = "";
	if (!rows.length) {
		$("stats").replaceChildren(...skeletons(4, "card stat loading"));
		$("list").replaceChildren(...skeletons(3));
	}
	const { data, error } = await db.from("feedback").select("*").order("created_at", { ascending: false });
	if (error) {
		if (!rows.length) $("stats").replaceChildren();
		if (!rows.length) $("list").replaceChildren();
		$("appMsg").textContent = "Não foi possível carregar: " + error.message;
		return;
	}
	rows = data.map((row) => ({ ...row, screenshots: row.screenshots || [], time: new Date(row.created_at).getTime() }));
	loadedAt = Date.now();
	renderStats();
	renderVersions();
	render();
	changeListeners.forEach((listener) => listener());
}

export const feedbackLoadedAt = () => loadedAt;

/* ---------- resumo ---------- */
function statCard(label, ...children) {
	return el("div", { class: "card stat" }, el("div", { class: "l" }, ...[].concat(label)), ...children);
}

function renderStats() {
	const total = rows.length;
	const avg = (list) => (list.length ? list.reduce((sum, row) => sum + row.rating, 0) / list.length : 0);
	const recent = rows.filter((row) => Date.now() - row.time < 30 * DAY);
	const previous = rows.filter((row) => Date.now() - row.time >= 30 * DAY && Date.now() - row.time < 60 * DAY);
	const count = (predicate) => rows.filter(predicate).length;
	const pct = (n) => (total ? Math.round((n / total) * 100) + "%" : "–");

	const trend = previous.length
		? el("div", { class: "s" }, el("b", { text: String(recent.length) }), " nos últimos 30 dias (" + previous.length + " nos 30 anteriores)")
		: el("div", { class: "s" }, el("b", { text: String(recent.length) }), " nos últimos 30 dias");

	const avgCard = statCard("Nota média", el("div", { class: "n", text: total ? decimal(avg(rows)) : "–" }));
	if (total) avgCard.append(starsNode(avg(rows)));
	if (recent.length) avgCard.append(el("div", { class: "s" }, "Últimos 30 dias: ", el("b", { text: decimal(avg(recent)) })));

	const bars = el("div", { class: "bars" });
	for (let star = 5; star >= 1; star--) {
		const n = count((row) => row.rating === star);
		const fill = el("b");
		fill.style.width = (total ? (n / total) * 100 : 0) + "%";
		bars.append(el("button", {
			class: "bar", type: "button", "data-star": String(star), "aria-pressed": "false",
			title: `Filtrar por ${star} estrela${star > 1 ? "s" : ""}`,
			onclick: () => setFilter({ rating: filters.rating === "eq:" + star ? "" : "eq:" + star }),
		}, el("span", { text: star + "★" }), el("i", {}, fill), el("span", { text: String(n) })));
	}

	const line = (label, n) => el("div", {}, el("span", { text: label }), el("b", {}, String(n), el("small", { text: " · " + pct(n) })));
	const mini = el("div", { class: "mini" },
		line("Com texto", count((row) => row.message)),
		line("Com prints", count((row) => row.screenshots.length)),
		line("Deixaram contato", count((row) => row.contact)));

	$("stats").replaceChildren(
		statCard("Avaliações", el("div", { class: "n", text: String(total) }), trend),
		avgCard,
		statCard("Distribuição das notas", bars),
		statCard("Engajamento", mini),
	);
}

function renderVersions() {
	const versions = [...new Set(rows.map((row) => row.app_version).filter(Boolean))]
		.sort((a, b) => b.localeCompare(a, undefined, { numeric: true }));
	$("fVersion").replaceChildren(el("option", { value: "", text: "Todas" }), ...versions.map((v) => el("option", { value: v, text: "v" + v })));
	if (filters.version && !versions.includes(filters.version)) filters.version = "";
}

/* ---------- lista ---------- */
function render() {
	syncControls();
	const visible = filtered();
	$("count").textContent = rows.length
		? (visible.length === rows.length ? rows.length + " avaliações" : "Mostrando " + visible.length + " de " + rows.length + " avaliações")
		: "";
	$("export").disabled = !visible.length;
	$("clear").hidden = !hasActiveFilters();
	renderUpdated();

	if (!visible.length) {
		const empty = el("div", { class: "empty-state" },
			el("b", { text: rows.length ? "Nenhuma avaliação com esses filtros" : "Ainda não chegou nenhuma avaliação" }),
			el("span", { text: rows.length ? "Ajuste ou limpe os filtros para ver mais." : "Quando alguém avaliar o app, aparece aqui e no seu e-mail." }));
		if (rows.length) empty.append(el("button", { class: "btn small", type: "button", text: "Limpar filtros", onclick: clearFilters }));
		$("list").replaceChildren(empty);
		return;
	}

	const chronological = filters.sort === "new" || filters.sort === "old";
	const nodes = [];
	let currentDay = "";
	visible.forEach((row) => {
		const label = dayLabel(new Date(row.time));
		if (chronological && label !== currentDay) {
			currentDay = label;
			nodes.push(el("h2", { class: "day", text: label }));
		}
		nodes.push(item(row));
	});
	$("list").replaceChildren(...nodes);
}

function renderUpdated() {
	$("updated").textContent = loadedAt ? "Atualizado " + ago(loadedAt) : "";
}

async function copy(text, done) {
	try {
		await navigator.clipboard.writeText(text);
		toast(done);
	} catch {
		toast("Não deu para copiar");
	}
}

function item(row) {
	const tone = row.rating >= 4 ? "hi" : row.rating === 3 ? "mid" : "lo";
	const unread = isUnread(row);
	const score = el("div", { class: "score" }, el("div", { class: "num " + tone, text: String(row.rating) }), starsNode(row.rating));

	const head = el("div", { class: "head" },
		unread && el("button", { class: "badge new", type: "button", title: "Marcar como lida", text: "Nova ✓", onclick: () => markRead(row.id) }),
		row.app_version && el("button", {
			class: "badge plain", type: "button", title: "Filtrar por esta versão", text: "v" + row.app_version,
			onclick: () => setFilter({ version: filters.version === row.app_version ? "" : row.app_version }),
		}),
		row.screenshots.length > 0 && el("span", { class: "badge plain", text: row.screenshots.length + (row.screenshots.length > 1 ? " prints" : " print") }),
		el("time", { class: "when", datetime: row.created_at, title: fullDate(row.created_at), text: ago(row.created_at) }));

	const long = (row.message || "").length > LONG_TEXT && !query();
	const text = el("p", { class: "text" + (row.message ? "" : " empty") + (long ? " clamp" : "") },
		row.message ? highlight(row.message, query()) : "Sem comentário.");
	const body = el("div", { class: "body" }, head, text);
	if (long) {
		const more = el("button", { class: "link", type: "button", text: "Ver mais" });
		more.addEventListener("click", () => {
			const clamped = text.classList.toggle("clamp");
			more.textContent = clamped ? "Ver mais" : "Ver menos";
		});
		body.append(more);
	}

	if (row.screenshots.length) {
		const thumbs = el("div", { class: "thumbs" }, ...row.screenshots.map(() => el("div", { class: "thumb loading" })));
		body.append(thumbs);
		lazyThumbs(row.screenshots, thumbs);
	}

	if (row.contact || row.message) {
		const foot = el("div", { class: "foot" });
		if (row.contact) {
			const reply = "mailto:" + encodeURIComponent(row.contact) + "?subject=" + encodeURIComponent(REPLY_SUBJECT);
			foot.append(
				el("span", { class: "contact" }, highlight(row.contact, query())),
				el("a", { class: "btn small", href: reply, text: "Responder" }),
				el("button", { class: "btn small ghost", type: "button", text: "Copiar e-mail", onclick: () => copy(row.contact, "E-mail copiado") }));
		} else {
			foot.append(el("span", { class: "contact none", text: "Sem contato" }));
		}
		if (row.message) {
			foot.append(el("button", { class: "btn small ghost", type: "button", text: "Copiar texto", onclick: () => copy(row.message, "Texto copiado") }));
		}
		body.append(foot);
	}
	return el("article", { class: "card item" + (unread ? " unread" : ""), id: "fb-" + row.id }, score, body);
}

const observer = "IntersectionObserver" in window ? new IntersectionObserver((entries) => {
	entries.forEach((entry) => {
		if (!entry.isIntersecting) return;
		observer.unobserve(entry.target);
		entry.target.__load();
	});
}, { rootMargin: "200px" }) : null;

const signedUrls = new Map();

function lazyThumbs(paths, container) {
	container.__load = () => loadThumbs(paths, container);
	if (observer) observer.observe(container); else container.__load();
}

async function loadThumbs(paths, container) {
	const key = paths.join("|");
	let urls = signedUrls.get(key);
	if (!urls) {
		const { data, error } = await db.storage.from(BUCKET).createSignedUrls(paths, SIGNED_URL_TTL);
		if (error) {
			container.replaceChildren(el("span", { class: "msg err", text: "Não foi possível carregar os prints." }));
			return;
		}
		urls = data.map((entry) => entry.signedUrl).filter(Boolean);
		signedUrls.set(key, urls);
		setTimeout(() => signedUrls.delete(key), (SIGNED_URL_TTL - 60) * 1000);
	}
	container.replaceChildren(...urls.map((url, index) =>
		el("button", { class: "thumb", type: "button", "aria-label": "Ampliar print " + (index + 1), onclick: () => openViewer(urls, index) },
			el("img", { src: url, alt: "Print " + (index + 1), loading: "lazy" }))));
}

/* ---------- filtros e ações ---------- */
function clearFilters() {
	setFilter({ ...DEFAULT_FILTERS, sort: filters.sort });
}

function exportCsv() {
	const cell = (value) => '"' + String(value ?? "").replace(/"/g, '""') + '"';
	const header = ["data", "nota", "mensagem", "contato", "versao", "prints"];
	const lines = filtered().map((row) => [
		row.created_at, row.rating, row.message, row.contact, row.app_version, row.screenshots.join(" "),
	].map(cell).join(","));
	const blob = new Blob(["﻿" + [header.join(","), ...lines].join("\r\n")], { type: "text/csv;charset=utf-8" });
	const link = el("a", { href: URL.createObjectURL(blob), download: "avaliacoes-" + new Date().toISOString().slice(0, 10) + ".csv" });
	document.body.append(link);
	link.click();
	link.remove();
	URL.revokeObjectURL(link.href);
	toast(lines.length + (lines.length === 1 ? " avaliação exportada" : " avaliações exportadas"));
}

export function focusSearch() {
	$("q").focus();
	$("q").select();
}

export function resetFeedback() {
	rows = [];
	loadedAt = 0;
	changeListeners.forEach((listener) => listener());
}

export function revealFeedback(id) {
	setFilter({ ...DEFAULT_FILTERS, sort: filters.sort });
	const node = $("fb-" + id);
	if (!node) return;
	node.scrollIntoView({ behavior: "smooth", block: "center" });
	node.classList.add("flash");
	setTimeout(() => node.classList.remove("flash"), 1600);
}

export function initFeedback() {
	Object.entries(SELECTS).forEach(([key, id]) => $(id).addEventListener("change", () => setFilter({ [key]: $(id).value })));
	const search = debounce(() => setFilter({ q: $("q").value }), SEARCH_DELAY);
	$("q").addEventListener("input", search);
	$("q").addEventListener("keydown", (event) => {
		if (event.key === "Escape" && $("q").value) {
			event.stopPropagation();
			setFilter({ q: "" });
		}
	});
	TOGGLES.forEach((key) => document.querySelector(`[data-toggle="${key}"]`)
		.addEventListener("click", () => setFilter({ [key]: !filters[key] })));
	$("clear").addEventListener("click", clearFilters);
	onReadChange(() => { if (rows.length) render(); });
	$("export").addEventListener("click", exportCsv);
	setInterval(renderUpdated, 30000);
}
