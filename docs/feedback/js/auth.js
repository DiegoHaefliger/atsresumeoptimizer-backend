import { db } from "./config.js";
import { $ } from "./dom.js";

let signupMode = false;
let shownUser;

function setMessage(text, ok = false) {
	$("loginMsg").textContent = text;
	$("loginMsg").className = "msg " + (ok ? "ok" : "err");
}

const FRIENDLY_ERRORS = {
	"Invalid login credentials": "E-mail ou senha incorretos.",
	"Email not confirmed": "Confirme o e-mail antes de entrar.",
	"User already registered": "Esse e-mail já tem senha. Use Entrar.",
};

function toggleMode() {
	signupMode = !signupMode;
	$("loginButton").textContent = signupMode ? "Criar senha" : "Entrar";
	$("toggleMode").textContent = signupMode ? "Já tenho senha. Entrar" : "Primeiro acesso? Criar senha";
	$("password").autocomplete = signupMode ? "new-password" : "current-password";
	setMessage("");
}

function togglePassword() {
	const visible = $("password").type === "password";
	$("password").type = visible ? "text" : "password";
	$("showPassword").textContent = visible ? "Ocultar" : "Mostrar";
	$("showPassword").setAttribute("aria-pressed", String(visible));
}

async function submit(event) {
	event.preventDefault();
	$("loginButton").disabled = true;
	$("loginButton").textContent = signupMode ? "Criando…" : "Entrando…";
	setMessage("");
	const credentials = { email: $("email").value.trim(), password: $("password").value };
	const { data, error } = signupMode ? await db.auth.signUp(credentials) : await db.auth.signInWithPassword(credentials);
	$("loginButton").disabled = false;
	$("loginButton").textContent = signupMode ? "Criar senha" : "Entrar";
	if (error) return setMessage(FRIENDLY_ERRORS[error.message] || error.message);
	if (signupMode && !data.session) setMessage("Enviamos um e-mail de confirmação. Confirme e volte aqui para entrar.", true);
}

export function initAuth(onChange) {
	const apply = (session) => {
		$("login").hidden = !!session;
		$("app").hidden = !session;
		const userId = session ? session.user.id : null;
		if (userId === shownUser) return;
		shownUser = userId;
		if (session) $("who").textContent = session.user.email;
		onChange(session);
		if (!session) $("email").focus();
	};
	$("toggleMode").addEventListener("click", toggleMode);
	$("showPassword").addEventListener("click", togglePassword);
	$("loginForm").addEventListener("submit", submit);
	$("logout").addEventListener("click", () => db.auth.signOut());
	db.auth.getSession().then(({ data }) => apply(data.session));
	db.auth.onAuthStateChange((_event, session) => apply(session));
}
