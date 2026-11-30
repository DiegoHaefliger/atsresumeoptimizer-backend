import { GITHUB_API } from "./config.js";
import { $, el, number, shortDate, skeletons } from "./dom.js";
import { githubJson } from "./github-api.js";

const INSTALLER = /\.(deb|dmg|msi|exe|rpm|AppImage)$/i;
const PLATFORMS = [[/\.msi$|\.exe$/i, "Windows"], [/arm64\.dmg$/i, "macOS (ARM)"], [/\.dmg$/i, "macOS (Intel)"], [/\.deb$|\.rpm$|\.AppImage$/i, "Linux"]];

let loadedAt = 0;

const platformOf = (name) => (PLATFORMS.find(([re]) => re.test(name)) || [null, name])[1];

export const downloadsLoadedAt = () => loadedAt;

export async function loadDownloads() {
	$("dlMsg").textContent = "";
	if (!loadedAt) {
		$("dlStats").replaceChildren(...skeletons(4, "card stat loading"));
		$("dlList").replaceChildren(...skeletons(2));
	}
	try {
		const { body } = await githubJson(GITHUB_API + "/releases?per_page=100");
		loadedAt = Date.now();
		render(body.filter((release) => !release.draft));
	} catch (error) {
		if (!loadedAt) $("dlStats").replaceChildren();
		if (!loadedAt) $("dlList").replaceChildren();
		$("dlMsg").textContent = "Não foi possível carregar os downloads: " + error.message;
	}
}

function render(releases) {
	const stats = releases.map((release) => {
		const assets = release.assets.filter((asset) => INSTALLER.test(asset.name));
		return { release, assets, total: assets.reduce((sum, asset) => sum + asset.download_count, 0) };
	});
	const grand = stats.reduce((sum, entry) => sum + entry.total, 0);
	const top = stats.reduce((best, entry) => (!best || entry.total > best.total ? entry : best), null);
	const latest = stats[0];
	const byPlatform = new Map();
	stats.forEach((entry) => entry.assets.forEach((asset) => {
		const key = platformOf(asset.name);
		byPlatform.set(key, (byPlatform.get(key) || 0) + asset.download_count);
	}));
	const pct = (n) => (grand ? " · " + Math.round((n / grand) * 100) + "%" : "");
	const mini = el("div", { class: "mini" }, ...[...byPlatform].sort((a, b) => b[1] - a[1])
		.map(([name, count]) => el("div", {}, el("span", { text: name }), el("b", {}, number(count), el("small", { text: pct(count) })))));

	const card = (label, value, sub) => el("div", { class: "card stat" },
		el("div", { class: "l", text: label }), el("div", { class: "n", text: value }), el("div", { class: "s", text: sub }));
	$("dlStats").replaceChildren(
		card("Downloads totais", number(grand), releases.length + " releases"),
		card("Última release", latest ? number(latest.total) : "–", latest ? latest.release.tag_name + " · " + shortDate(latest.release.published_at) : ""),
		card("Mais baixada", top ? number(top.total) : "–", top ? top.release.tag_name : ""),
		el("div", { class: "card stat" }, el("div", { class: "l", text: "Por plataforma" }), mini),
	);

	if (!stats.length) {
		$("dlList").replaceChildren(el("div", { class: "empty-state" }, el("b", { text: "Nenhuma release publicada" })));
		return;
	}
	$("dlList").replaceChildren(...stats.map(({ release, assets, total }) => {
		const max = Math.max(1, ...assets.map((asset) => asset.download_count));
		const header = el("div", { class: "top" },
			el("a", { class: "tag", href: release.html_url, target: "_blank", rel: "noreferrer", text: release.tag_name }),
			release.prerelease && el("span", { class: "badge plain", text: "pré-release" }),
			el("span", { class: "badge plain", text: shortDate(release.published_at) }),
			el("span", { class: "total" }, number(total), el("small", { text: " downloads" })));
		const lines = assets.map((asset) => {
			const fill = el("b");
			fill.style.width = (asset.download_count / max) * 100 + "%";
			return el("div", { class: "asset", title: asset.name },
				el("span", { text: platformOf(asset.name) }), el("i", {}, fill), el("span", { text: number(asset.download_count) }));
		});
		return el("article", { class: "card dl" }, header, el("div", { class: "assets" }, ...lines));
	}));
}
