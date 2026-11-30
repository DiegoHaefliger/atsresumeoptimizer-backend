package com.diegohaefliger.atsresumeoptimizer.ai.application;

import static com.diegohaefliger.atsresumeoptimizer.ai.application.ProviderCredentials.baseUrlOf;
import static com.diegohaefliger.atsresumeoptimizer.ai.application.ProviderCredentials.blankToNull;

import com.diegohaefliger.atsresumeoptimizer.ai.domain.InvalidAiSettingsException;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
class AiConnectionTester {

	private static final Logger LOGGER = LoggerFactory.getLogger(AiConnectionTester.class);
	private static final String CONNECTION_TEST_PROMPT = "Responda apenas com a palavra OK.";

	private final ProviderCredentials credentials;
	private final ChatModelFactory chatModelFactory;
	private final AiModelCatalog modelCatalog;
	private final AiFailureExplainer failureExplainer;

	AiConnectionTester(ProviderCredentials credentials, ChatModelFactory chatModelFactory, AiModelCatalog modelCatalog,
			AiFailureExplainer failureExplainer) {
		this.credentials = credentials;
		this.chatModelFactory = chatModelFactory;
		this.modelCatalog = modelCatalog;
		this.failureExplainer = failureExplainer;
	}

	AiConnectionTestResult test(AiProviderTestCommand command) {
		String baseUrl = baseUrlOf(command.provider(), command.baseUrl());
		if (command.provider().requiresBaseUrl() && baseUrl == null) {
			throw new InvalidAiSettingsException("Informe a URL base do provedor " + command.provider().label() + " antes de testar.");
		}
		String apiKey = credentials.resolveApiKey(command.provider(), command.apiKey(), command.baseUrl());
		if (command.provider().requiresApiKey() && !StringUtils.hasText(apiKey)) {
			throw new InvalidAiSettingsException("Cole a chave de API do " + command.provider().label() + " antes de testar.");
		}
		if (!StringUtils.hasText(command.model())) {
			throw new InvalidAiSettingsException("Escolha o modelo antes de testar.");
		}
		AiRuntimeSettings settings = new AiRuntimeSettings(command.provider(), apiKey, baseUrl,
				command.model().strip(), blankToNull(command.heavyModel()), command.temperature().doubleValue(),
				command.maxOutputTokens(), Duration.ofSeconds(command.timeoutSeconds()));
		long start = System.nanoTime();
		try {
			chatModelFactory.create(settings, settings.model(), settings.maxOutputTokens())
					.chat(ChatRequest.builder().messages(UserMessage.from(CONNECTION_TEST_PROMPT)).build());
			return new AiConnectionTestResult(true, settings.provider(), settings.model(), elapsedMillis(start),
					"Conexão funcionando.", null);
		} catch (RuntimeException exception) {
			LOGGER.warn("Teste de conexão com {} ({}) falhou", settings.provider(), settings.model(), exception);
			AiFailure failure = failureExplainer.explain(new AiFailureContext(settings.provider(), settings.model(), baseUrl),
					exception);
			return new AiConnectionTestResult(false, settings.provider(), settings.model(), elapsedMillis(start),
					failure.message(), failure.kind());
		}
	}

	AiModelList listModels(AiModelQuery query) {
		String baseUrl = baseUrlOf(query.provider(), query.baseUrl());
		if (query.provider().requiresBaseUrl() && baseUrl == null) {
			return suggested(query.provider(), "Informe a URL base pra listar os modelos do provedor.");
		}
		String apiKey = credentials.resolveApiKey(query.provider(), query.apiKey(), query.baseUrl());
		if (query.provider().requiresApiKey() && !StringUtils.hasText(apiKey)) {
			return suggested(query.provider(), "Informe a chave de API pra listar todos os modelos da sua conta.");
		}
		try {
			List<String> models = modelCatalog.list(query.provider(), apiKey, baseUrl);
			return models.isEmpty()
					? suggested(query.provider(), "O provedor não devolveu nenhum modelo de chat.")
					: new AiModelList(query.provider(), AiModelListSource.PROVIDER, models, null, null);
		} catch (RuntimeException exception) {
			LOGGER.warn("Listagem de modelos de {} falhou", query.provider(), exception);
			AiFailure failure = failureExplainer.explain(new AiFailureContext(query.provider(), null, baseUrl), exception);
			return new AiModelList(query.provider(), AiModelListSource.SUGGESTED, query.provider().suggestedModels(),
					failure.message() + " Mostrando os modelos sugeridos.", failure.kind());
		}
	}

	private AiModelList suggested(AiProvider provider, String message) {
		return new AiModelList(provider, AiModelListSource.SUGGESTED, provider.suggestedModels(), message, null);
	}

	private static long elapsedMillis(long startNanos) {
		return Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
	}
}
