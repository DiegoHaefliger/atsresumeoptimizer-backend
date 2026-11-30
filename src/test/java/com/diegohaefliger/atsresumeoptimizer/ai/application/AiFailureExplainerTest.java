package com.diegohaefliger.atsresumeoptimizer.ai.application;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.exception.AuthenticationException;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.exception.RateLimitException;
import java.net.ConnectException;
import org.junit.jupiter.api.Test;

class AiFailureExplainerTest {

	private static final AiFailureContext GEMINI = new AiFailureContext(AiProvider.GEMINI, "gemini-2.5-flash", null);
	private static final AiFailureContext COMPATIBLE = new AiFailureContext(AiProvider.OPENAI_COMPATIBLE, "Gemini 2.5 Pro",
			"https://generativelanguage.googleapis.com/v1beta/openai");

	private final AiFailureExplainer explainer = new AiFailureExplainer();

	@Test
	void explainsTheGoogleModelNameFormatErrorInsteadOfShowingTheRawJson() {
		RuntimeException raw = new RuntimeException("[{ \"error\": { \"code\": 400, \"message\": \"* GenerateContentRequest.model:"
				+ " unexpected model name format\\n\", \"status\": \"INVALID_ARGUMENT\" } } ]");

		assertThat(explainer.explain(COMPATIBLE, raw)).isEqualTo("O nome de modelo \"Gemini 2.5 Pro\" não está no formato que"
				+ " o provedor aceita. Escolha um modelo da lista ou digite o nome exato, sem espaços (ex.: gemini-2.5-flash).");
	}

	@Test
	void explainsARejectedKey() {
		assertThat(explainer.explain(GEMINI, new AuthenticationException("API key not valid")))
				.startsWith("O Google Gemini recusou a chave de API.");
		assertThat(explainer.explain(GEMINI, new RuntimeException("{\"error\":{\"code\":400,\"message\":\"API key not valid."
				+ " Please pass a valid API key.\",\"status\":\"INVALID_ARGUMENT\"}}")))
				.startsWith("O Google Gemini recusou a chave de API.");
	}

	@Test
	void separatesNoCreditFromRateLimit() {
		assertThat(explainer.explain(GEMINI, new RateLimitException("RESOURCE_EXHAUSTED"))).contains("limite de uso");
		assertThat(explainer.explain(new AiFailureContext(AiProvider.OPENAI, "gpt-4o", null),
				new RuntimeException("You exceeded your current quota, please check your plan and billing details.")))
				.contains("sem créditos");
	}

	@Test
	void pointsToTheModelWhenTheProviderDoesNotKnowIt() {
		assertThat(explainer.explain(GEMINI, new HttpException(404, "models/gemini-9 is not found for API version v1beta")))
				.startsWith("O modelo \"gemini-2.5-flash\" não existe no Google Gemini");
	}

	@Test
	void pointsToTheBaseUrlWhenACompatibleServiceAnswers404WithoutMentioningTheModel() {
		assertThat(explainer.explain(COMPATIBLE, new HttpException(404, "<html>Not Found</html>")))
				.startsWith("O endereço https://generativelanguage.googleapis.com/v1beta/openai não respondeu");
	}

	@Test
	void tellsToOpenOllamaWhenItIsNotRunning() {
		AiFailureContext ollama = new AiFailureContext(AiProvider.OLLAMA, "llama3.1:8b", "http://localhost:11434");

		assertThat(explainer.explain(ollama, new RuntimeException("falhou", new ConnectException("Connection refused"))))
				.isEqualTo("Não deu pra falar com o Ollama em http://localhost:11434. Confira se o Ollama está aberto no seu"
						+ " computador e se o modelo foi baixado.");
	}

	@Test
	void doesNotMistakeATokenCountForAServerError() {
		assertThat(explainer.explain(GEMINI, new RuntimeException("max_tokens must be at most 500 for this model")))
				.isEqualTo("max_tokens must be at most 500 for this model");
	}

	@Test
	void showsTheRawProviderMessageWhenNothingMatches() {
		String raw = "{\"error\":{\"code\":400,\"message\":\"Something odd\"}}";

		assertThat(explainer.explain(GEMINI, new RuntimeException(raw))).isEqualTo(raw);
		assertThat(explainer.explain(GEMINI, new RuntimeException((String) null)))
				.isEqualTo("O Google Gemini recusou o pedido, sem dizer o motivo.");
	}

	@Test
	void explainsTheAnthropicLowCreditErrorFromTheScreenshot() {
		RuntimeException raw = new RuntimeException("{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\","
				+ "\"message\":\"Your credit balance is too low to access the Anthropic API. Please go to Plans & Billing to"
				+ " upgrade or purchase credits.\"},\"request_id\":\"req_011ChZFMfdq5jRFUtUgG94LT\"}");
		AiFailureContext anthropic = new AiFailureContext(AiProvider.ANTHROPIC, "claude-haiku-5-5", null);

		assertThat(explainer.explain(anthropic, raw)).isEqualTo("Sua conta no Anthropic (Claude) está sem créditos ou sem"
				+ " cobrança ativa. Adicione créditos na página de cobrança do provedor e teste de novo.");
	}

	@Test
	void explainsTheGooglePermissionDeniedFromTheScreenshot() {
		RuntimeException raw = new RuntimeException("{ \"error\": { \"code\": 403, \"message\": \"Permission denied on the"
				+ " service.\", \"status\": \"PERMISSION_DENIED\", \"details\": [ { \"reason\": \"ACCESS_DENIED\","
				+ " \"domain\": \"googleapis.com\" } ] } }");

		assertThat(explainer.explain(GEMINI, raw)).isEqualTo("O Google Gemini recusou o acesso. A chave pode não ter"
				+ " permissão pra esse modelo ou a API pode estar desativada na sua conta.");
	}

	@Test
	void explainsAConnectionFailureThatArrivesOnlyAsText() {
		AiFailureContext ollama = new AiFailureContext(AiProvider.OLLAMA, "llama3.1:8b", "http://localhost:11434");
		String expected = "Não deu pra falar com o Ollama em http://localhost:11434. Confira se o Ollama está aberto no seu"
				+ " computador e se o modelo foi baixado.";

		assertThat(explainer.explain(ollama, new RuntimeException("java.net.ConnectException"))).isEqualTo(expected);
		assertThat(explainer.explain(ollama, new IllegalStateException("Não deu pra falar com o provedor.",
				new ConnectException()))).isEqualTo(expected);
	}
}
