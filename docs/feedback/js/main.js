import { initAuth } from "./auth.js";
import { $ } from "./dom.js";
import { downloadsLoadedAt, loadDownloads } from "./downloads.js";
import { feedbackLoadedAt, focusSearch, initFeedback, loadFeedback, resetFeedback, revealFeedback } from "./feedback.js";
import { githubLoadedAt, loadGithub } from "./github.js";
import { initNotifications } from "./notifications.js";
import { initTabs } from "./tabs.js";
import { initTheme } from "./theme.js";
import { initViewer } from "./viewer.js";

const STALE_AFTER = 5 * 60000;

const SECTIONS = {
	avaliacoes: { load: loadFeedback, loadedAt: feedbackLoadedAt },
	notificacoes: { load: loadFeedback, loadedAt: feedbackLoadedAt },
	downloads: { load: loadDownloads, loadedAt: downloadsLoadedAt },
	github: { load: loadGithub, loadedAt: githubLoadedAt },
};

let signedIn = false;

async function refresh(name, force) {
	const button = $("reload");
	button.disabled = true;
	button.classList.add("busy");
	try {
		await SECTIONS[name].load(force);
	} finally {
		button.disabled = false;
		button.classList.remove("busy");
	}
}

const tabs = initTabs((name) => {
	if (signedIn && !SECTIONS[name].loadedAt()) refresh(name, false);
});

const isTyping = (target) => target.closest("input, select, textarea, [contenteditable]");

document.addEventListener("keydown", (event) => {
	if (!signedIn || event.ctrlKey || event.metaKey || event.altKey || isTyping(event.target) || $("viewer").open) return;
	if (event.key === "/" && tabs.current() === "avaliacoes") {
		event.preventDefault();
		focusSearch();
	} else if (event.key === "r" || event.key === "R") {
		refresh(tabs.current(), true);
	}
});

document.addEventListener("visibilitychange", () => {
	if (!signedIn || document.hidden) return;
	const name = tabs.current();
	const loadedAt = SECTIONS[name].loadedAt();
	if (loadedAt && Date.now() - loadedAt > STALE_AFTER) refresh(name, true);
});

$("reload").addEventListener("click", () => refresh(tabs.current(), true));

initTheme();
initViewer();
initFeedback();
initNotifications((id) => {
	tabs.select("avaliacoes");
	revealFeedback(id);
});
initAuth((session) => {
	signedIn = !!session;
	if (!signedIn) return resetFeedback();
	tabs.start();
	if (SECTIONS[tabs.current()].load !== loadFeedback) refresh("avaliacoes", false);
});
