import { $ } from "./dom.js";

const TABS = ["avaliacoes", "notificacoes", "downloads", "github"];
const DEFAULT_TAB = TABS[0];

const fromHash = () => {
	const name = location.hash.slice(1);
	return TABS.includes(name) ? name : DEFAULT_TAB;
};

export function initTabs(onShow) {
	let current = null;

	const select = (name, focus = false) => {
		current = name;
		TABS.forEach((tab) => {
			const active = tab === name;
			$("tab-" + tab).setAttribute("aria-selected", String(active));
			$("tab-" + tab).tabIndex = active ? 0 : -1;
			$("pane-" + tab).hidden = !active;
		});
		if (focus) $("tab-" + name).focus();
		if (location.hash.slice(1) !== name) history.replaceState(null, "", "#" + name);
		onShow(name);
	};

	TABS.forEach((tab, index) => {
		$("tab-" + tab).addEventListener("click", () => select(tab));
		$("tab-" + tab).addEventListener("keydown", (event) => {
			const delta = { ArrowRight: 1, ArrowLeft: -1 }[event.key];
			if (!delta) return;
			event.preventDefault();
			select(TABS[(index + delta + TABS.length) % TABS.length], true);
		});
	});
	window.addEventListener("hashchange", () => select(fromHash()));

	return {
		start: () => select(fromHash()),
		select,
		current: () => current,
	};
}
