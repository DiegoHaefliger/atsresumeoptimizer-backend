import { storage } from "./dom.js";

const SEEN_KEY = "ats-feedback-last-seen";
const READ_KEY = "ats-feedback-read-ids";

let lastSeen = Number(storage.get(SEEN_KEY, 0)) || 0;
const readIds = new Set(storage.get(READ_KEY, []));
const listeners = [];

const notify = () => listeners.forEach((listener) => listener());

export const isUnread = (row) => row.time > lastSeen && !readIds.has(row.id);

export function onReadChange(listener) {
	listeners.push(listener);
}

export function markRead(id) {
	readIds.add(id);
	storage.set(READ_KEY, [...readIds]);
	notify();
}

export function markAllRead(rows) {
	lastSeen = Math.max(lastSeen, ...rows.map((row) => row.time));
	readIds.clear();
	storage.set(SEEN_KEY, lastSeen);
	storage.set(READ_KEY, []);
	notify();
}
