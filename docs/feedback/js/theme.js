import { $ } from "./dom.js";

const THEME_KEY = "ats-feedback-theme";
const BUTTONS = ["theme", "themeLogin"];
const media = window.matchMedia("(prefers-color-scheme: dark)");
const currentTheme = () => document.documentElement.dataset.theme || (media.matches ? "dark" : "light");

function paint() {
	const dark = currentTheme() === "dark";
	BUTTONS.forEach((id) => { $(id).textContent = dark ? "☀" : "☾"; });
}

function toggle() {
	const next = currentTheme() === "dark" ? "light" : "dark";
	document.documentElement.dataset.theme = next;
	try { localStorage.setItem(THEME_KEY, next); } catch { /* sem storage */ }
	paint();
}

export function initTheme() {
	BUTTONS.forEach((id) => $(id).addEventListener("click", toggle));
	media.addEventListener("change", paint);
	paint();
}
