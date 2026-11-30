package com.diegohaefliger.atsresumeoptimizer.ai.application;

import dev.langchain4j.exception.AuthenticationException;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.exception.InternalServerException;
import dev.langchain4j.exception.ModelNotFoundException;
import dev.langchain4j.exception.RateLimitException;
import dev.langchain4j.exception.TimeoutException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
class AiFailureExplainer {

	private static final int UNAUTHORIZED = 401;
	private static final int PAYMENT_REQUIRED = 402;
	private static final int FORBIDDEN = 403;
	private static final int NOT_FOUND = 404;
	private static final int TOO_MANY_REQUESTS = 429;
	private static final int SERVER_ERROR = 500;
	private static final Pattern STATUS = Pattern.compile("(?:status|code|http)\\D{0,15}([45]\\d\\d)\\b");

	private static final List<String> NO_CREDIT = List.of("insufficient_quota", "exceeded your current quota",
			"credit balance is too low", "billing", "payment required", "insufficient balance");
	private static final List<String> RATE_LIMIT = List.of("rate limit", "rate_limit", "resource_exhausted",
			"too many requests", "quota exceeded");
	private static final List<String> MODEL_NAME_FORMAT = List.of("unexpected model name format", "invalid model name");
	private static final List<String> INVALID_KEY = List.of("invalid api key", "invalid_api_key", "incorrect api key",
			"api key not valid", "api_key_invalid", "invalid x-api-key", "unauthorized");
	private static final List<String> MODEL_NOT_FOUND = List.of("model_not_found", "model not found", "does not exist",
			"is not found", "no such model", "unknown model", "not_found_error");
	private static final List<String> PERMISSION = List.of("permission_denied", "permission denied", "forbidden");
	private static final List<String> TIMEOUT = List.of("timed out", "timeout");
	private static final List<String> UNREACHABLE = List.of("connectexception", "connection refused", "unknownhost",
			"unresolvedaddress", "no route to host", "failed to connect", "nodename nor servname", "closedchannel");
	private static final List<String> SERVER_DOWN = List.of("overloaded", "unavailable", "internal server error",
			"bad gateway");

	private record Failure(List<Throwable> chain, String text, Optional<Integer> status) {

		boolean is(Class<? extends Throwable> type) {
			return chain.stream().anyMatch(type::isInstance);
		}

		boolean mentions(List<String> fragments) {
			return fragments.stream().anyMatch(text::contains);
		}

		boolean status(int code) {
			return status.filter(value -> value == code).isPresent();
		}

		boolean serverError() {
			return status.filter(value -> value >= SERVER_ERROR).isPresent();
		}
	}

	private record Rule(AiFailureKind kind, BiPredicate<AiFailureContext, Failure> matches,
			BiFunction<AiFailureContext, Failure, String> message) {
	}

	private static final List<Rule> RULES = List.of(
			new Rule(AiFailureKind.NO_CREDIT, (context, failure) -> failure.status(PAYMENT_REQUIRED) || failure.mentions(NO_CREDIT),
					(context, failure) -> "Sua conta no " + context.providerLabel() + " está sem créditos ou sem cobrança"
							+ " ativa. Adicione créditos na página de cobrança do provedor e teste de novo."),
			new Rule(AiFailureKind.RATE_LIMIT, (context, failure) -> failure.is(RateLimitException.class) || failure.status(TOO_MANY_REQUESTS)
					|| failure.mentions(RATE_LIMIT),
					(context, failure) -> "O " + context.providerLabel() + " recusou por limite de uso. No plano grátis isso"
							+ " é comum: espere um ou dois minutos e teste de novo, ou escolha um modelo mais leve."),
			new Rule(AiFailureKind.INVALID_MODEL, (context, failure) -> failure.mentions(MODEL_NAME_FORMAT),
					(context, failure) -> "O nome de modelo \"" + context.model() + "\" não está no formato que o provedor"
							+ " aceita. Escolha um modelo da lista ou digite o nome exato, sem espaços (ex.: gemini-2.5-flash)."),
			new Rule(AiFailureKind.INVALID_KEY, (context, failure) -> failure.is(AuthenticationException.class) || failure.status(UNAUTHORIZED)
					|| failure.mentions(INVALID_KEY),
					(context, failure) -> "O " + context.providerLabel() + " recusou a chave de API. Confira se copiou a"
							+ " chave inteira e se ela é deste provedor. Se acabou de criar, espere um minuto e teste de novo."),
			new Rule(AiFailureKind.INVALID_BASE_URL, (context, failure) -> context.provider().requiresBaseUrl() && failure.status(NOT_FOUND)
					&& !failure.text().contains("model"),
					(context, failure) -> "O endereço " + context.baseUrl() + " não respondeu como uma API compatível com"
							+ " OpenAI. Confira a URL base na documentação do serviço (normalmente termina em /v1)."),
			new Rule(AiFailureKind.INVALID_MODEL, (context, failure) -> failure.is(ModelNotFoundException.class) || failure.status(NOT_FOUND)
					|| failure.mentions(MODEL_NOT_FOUND),
					(context, failure) -> "O modelo \"" + context.model() + "\" não existe no " + context.providerLabel()
							+ " ou sua conta não tem acesso a ele. Clique em Atualizar lista e escolha um modelo da lista."),
			new Rule(AiFailureKind.PERMISSION_DENIED, (context, failure) -> failure.status(FORBIDDEN) || failure.mentions(PERMISSION),
					(context, failure) -> "O " + context.providerLabel() + " recusou o acesso. A chave pode não ter permissão"
							+ " pra esse modelo ou a API pode estar desativada na sua conta."),
			new Rule(AiFailureKind.TIMEOUT, (context, failure) -> failure.is(TimeoutException.class) || failure.is(HttpTimeoutException.class)
					|| failure.mentions(TIMEOUT),
					(context, failure) -> "O " + context.providerLabel() + " demorou demais pra responder. Tente de novo; se"
							+ " continuar, aumente o tempo limite em Parâmetros de geração."),
			new Rule(AiFailureKind.UNREACHABLE, (context, failure) -> failure.is(ConnectException.class) || failure.is(UnknownHostException.class)
					|| failure.mentions(UNREACHABLE), (context, failure) -> unreachable(context)),
			new Rule(AiFailureKind.PROVIDER_UNAVAILABLE, (context, failure) -> failure.is(InternalServerException.class) || failure.serverError()
					|| failure.mentions(SERVER_DOWN),
					(context, failure) -> "O " + context.providerLabel() + " está instável agora (erro do lado dele). Tente"
							+ " de novo em alguns minutos ou coloque outro provedor na fila como reserva."));

	AiFailure explain(AiFailureContext context, Throwable throwable) {
		Failure failure = failureOf(throwable);
		return RULES.stream()
				.filter(rule -> rule.matches().test(context, failure))
				.findFirst()
				.map(rule -> new AiFailure(rule.kind(), rule.message().apply(context, failure)))
				.orElseGet(() -> new AiFailure(AiFailureKind.UNKNOWN, unknown(context, throwable)));
	}

	private static String unreachable(AiFailureContext context) {
		if (context.provider() == AiProvider.OLLAMA) {
			return "Não deu pra falar com o Ollama em " + context.baseUrl() + ". Confira se o Ollama está aberto no seu"
					+ " computador e se o modelo foi baixado.";
		}
		return StringUtils.hasText(context.baseUrl())
				? "Não deu pra conectar em " + context.baseUrl() + ". Confira a URL base e a sua internet."
				: "Não deu pra conectar ao " + context.providerLabel() + ". Confira a sua internet e tente de novo.";
	}

	private static String unknown(AiFailureContext context, Throwable throwable) {
		return Optional.ofNullable(throwable.getMessage())
				.filter(StringUtils::hasText)
				.map(String::strip)
				.orElse("O " + context.providerLabel() + " recusou o pedido, sem dizer o motivo.");
	}

	private static Failure failureOf(Throwable throwable) {
		List<Throwable> chain = new ArrayList<>();
		StringBuilder text = new StringBuilder();
		Integer status = null;
		for (Throwable current = throwable; current != null && !chain.contains(current); current = current.getCause()) {
			chain.add(current);
			text.append(current.getClass().getSimpleName()).append(' ');
			Optional.ofNullable(current.getMessage()).ifPresent(message -> text.append(message).append(' '));
			if (status == null && current instanceof HttpException http) {
				status = http.statusCode();
			}
		}
		String lower = text.toString().toLowerCase(Locale.ROOT);
		if (status == null) {
			Matcher matcher = STATUS.matcher(lower);
			status = matcher.find() ? Integer.valueOf(matcher.group(1)) : null;
		}
		return new Failure(List.copyOf(chain), lower, Optional.ofNullable(status));
	}
}
