import { $ } from "./dom.js";

let gallery = { urls: [], index: 0 };

function paint() {
	const { urls, index } = gallery;
	$("viewerImg").src = urls[index];
	$("viewerOpen").href = urls[index];
	$("viewerCount").textContent = (index + 1) + " de " + urls.length;
	$("prev").hidden = $("next").hidden = urls.length < 2;
}

function step(delta) {
	gallery.index = (gallery.index + delta + gallery.urls.length) % gallery.urls.length;
	paint();
}

export function openViewer(urls, index) {
	gallery = { urls, index };
	paint();
	if (!$("viewer").open) $("viewer").showModal();
	$("viewerClose").focus();
}

export function initViewer() {
	$("prev").addEventListener("click", () => step(-1));
	$("next").addEventListener("click", () => step(1));
	$("viewerClose").addEventListener("click", () => $("viewer").close());
	$("viewer").addEventListener("click", (event) => { if (event.target === $("viewer")) $("viewer").close(); });
	$("viewer").addEventListener("keydown", (event) => {
		if (gallery.urls.length < 2) return;
		if (event.key === "ArrowLeft") step(-1);
		if (event.key === "ArrowRight") step(1);
	});
}
