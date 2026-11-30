const timeFormat = new Intl.DateTimeFormat("pt-BR", { timeStyle: "short" });

export async function githubJson(url, accept = "application/vnd.github+json") {
	const response = await fetch(url, { headers: { Accept: accept } });
	if (response.status === 403 || response.status === 429) {
		const reset = Number(response.headers.get("x-ratelimit-reset")) * 1000;
		const when = reset ? " Libera às " + timeFormat.format(new Date(reset)) + "." : " Tente em alguns minutos.";
		throw new Error("limite de consultas sem login do GitHub atingido (60 por hora)." + when);
	}
	if (!response.ok) throw new Error("GitHub respondeu HTTP " + response.status);
	return { body: await response.json(), headers: response.headers };
}
