export const DAY = 86400000;
const TOAST_MS = 2200;

export const $ = (id) => document.getElementById(id);

const rtf = new Intl.RelativeTimeFormat("pt-BR", { numeric: "auto" });
const dayFormat = new Intl.DateTimeFormat("pt-BR", { weekday: "long", day: "numeric", month: "long" });
const dayYearFormat = new Intl.DateTimeFormat("pt-BR", { day: "numeric", month: "long", year: "numeric" });
const fullFormat = new Intl.DateTimeFormat("pt-BR", { dateStyle: "full", timeStyle: "short" });
const shortFormat = new Intl.DateTimeFormat("pt-BR", { dateStyle: "medium" });
const numberFormat = new Intl.NumberFormat("pt-BR");

export function el(tag, props = {}, ...children) {
	const node = document.createElement(tag);
	for (const [key, value] of Object.entries(props)) {
		if (value == null || value === false) continue;
		if (key === "class") node.className = value;
		else if (key === "text") node.textContent = value;
		else if (key.startsWith("on")) node.addEventListener(key.slice(2), value);
		else node.setAttribute(key, value);
	}
	children.forEach((child) => child != null && child !== false && node.append(child));
	return node;
}

export function ago(value) {
	const diff = new Date(value).getTime() - Date.now();
	const abs = Math.abs(diff);
	if (abs < 60000) return "agora";
	if (abs < 3600000) return rtf.format(Math.round(diff / 60000), "minute");
	if (abs < DAY) return rtf.format(Math.round(diff / 3600000), "hour");
	if (abs < 30 * DAY) return rtf.format(Math.round(diff / DAY), "day");
	return shortFormat.format(new Date(value));
}

export const fullDate = (value) => fullFormat.format(new Date(value));
export const shortDate = (value) => shortFormat.format(new Date(value));
export const number = (value) => numberFormat.format(value);
export const decimal = (value) => value.toFixed(1).replace(".", ",");

export function dayLabel(date) {
	const start = (d) => new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
	const days = Math.round((start(new Date()) - start(date)) / DAY);
	if (days === 0) return "Hoje";
	if (days === 1) return "Ontem";
	if (days < 7) return dayFormat.format(date);
	return dayYearFormat.format(date);
}

export function starsNode(rating) {
	const rounded = Math.round(rating);
	return el("span", { class: "stars", role: "img", "aria-label": decimal(rating) + " de 5 estrelas" },
		"★".repeat(rounded), el("span", { class: "off", text: "★".repeat(5 - rounded) }));
}

export function highlight(text, query) {
	const fragment = document.createDocumentFragment();
	if (!query) {
		fragment.append(text);
		return fragment;
	}
	const lower = text.toLowerCase();
	let cursor = 0;
	for (let hit = lower.indexOf(query); hit !== -1; hit = lower.indexOf(query, cursor)) {
		fragment.append(text.slice(cursor, hit), el("mark", { text: text.slice(hit, hit + query.length) }));
		cursor = hit + query.length;
	}
	fragment.append(text.slice(cursor));
	return fragment;
}

export function skeletons(count, className = "skeleton") {
	return Array.from({ length: count }, () => el("div", { class: className }));
}

let toastTimer = 0;
export function toast(message) {
	const node = $("toast");
	node.textContent = message;
	node.hidden = false;
	clearTimeout(toastTimer);
	toastTimer = setTimeout(() => { node.hidden = true; }, TOAST_MS);
}

export function debounce(fn, wait) {
	let timer = 0;
	return (...args) => {
		clearTimeout(timer);
		timer = setTimeout(() => fn(...args), wait);
	};
}

export const storage = {
	get(key, fallback) {
		try {
			const raw = localStorage.getItem(key);
			return raw == null ? fallback : JSON.parse(raw);
		} catch {
			return fallback;
		}
	},
	set(key, value) {
		try { localStorage.setItem(key, JSON.stringify(value)); } catch { /* sem storage */ }
	},
};
