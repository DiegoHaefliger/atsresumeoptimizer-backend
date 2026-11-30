import { $, ago, el, fullDate, starsNode, toast } from "./dom.js";
import { feedbackRows, onFeedbackChange } from "./feedback.js";
import { isUnread, markAllRead, markRead, onReadChange } from "./read-state.js";

const BASE_TITLE = "Avaliações · ATS Resume Optimizer";
const PREVIEW = 220;

let openFeedback = () => {};

const plural = (n, one, many) => (n === 1 ? one : many.replace("#", n));

function render() {
	const rows = feedbackRows();
	const unread = rows.filter(isUnread);
	const count = unread.length;

	$("notifyCount").hidden = !count;
	$("notifyCount").textContent = String(count);
	document.title = count ? `(${count}) ${BASE_TITLE}` : BASE_TITLE;

	$("notifyTitle").textContent = count
		? plural(count, "1 comentário não visualizado", "# comentários não visualizados")
		: "Tudo em dia";
	$("notifySub").textContent = count
		? "Mais antigo " + ago(unread[unread.length - 1].created_at) + " · mais recente " + ago(unread[0].created_at)
		: rows.length ? "Último comentário chegou " + ago(rows[0].created_at) : "Nenhum comentário recebido ainda";
	$("notifyAll").hidden = !count;

	if (!count) {
		$("notifyList").replaceChildren(el("div", { class: "empty-state" },
			el("b", { text: "Nenhuma notificação pendente" }),
			el("span", { text: "Avaliações novas aparecem aqui até você marcar como lidas." })));
		return;
	}
	$("notifyList").replaceChildren(...unread.map(notice));
}

function notice(row) {
	const tone = row.rating >= 4 ? "hi" : row.rating === 3 ? "mid" : "lo";
	const message = row.message || "";
	const preview = message.length > PREVIEW ? message.slice(0, PREVIEW).trimEnd() + "…" : message;
	const meta = [row.app_version && "v" + row.app_version, row.screenshots.length > 0 && plural(row.screenshots.length, "1 print", "# prints"), row.contact]
		.filter(Boolean).join(" · ");
	return el("article", { class: "card notice" },
		el("div", { class: "num " + tone, text: String(row.rating) }),
		el("div", { class: "notice-body" },
			el("div", { class: "head" }, starsNode(row.rating),
				el("time", { class: "when", datetime: row.created_at, title: fullDate(row.created_at), text: ago(row.created_at) })),
			el("p", { class: "text" + (message ? "" : " empty"), text: preview || "Sem comentário." }),
			meta && el("div", { class: "s", text: meta })),
		el("div", { class: "notice-actions" },
			el("button", { class: "btn small", type: "button", text: "Abrir", onclick: () => { markRead(row.id); openFeedback(row.id); } }),
			el("button", { class: "btn small ghost", type: "button", text: "Marcar como lida", onclick: () => markRead(row.id) })));
}

export function initNotifications(onOpen) {
	openFeedback = onOpen;
	$("notifyAll").addEventListener("click", () => {
		markAllRead(feedbackRows());
		toast("Todas marcadas como lidas");
	});
	onFeedbackChange(render);
	onReadChange(render);
}
