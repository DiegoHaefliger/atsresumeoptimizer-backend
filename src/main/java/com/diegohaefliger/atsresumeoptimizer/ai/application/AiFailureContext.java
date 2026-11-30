package com.diegohaefliger.atsresumeoptimizer.ai.application;

record AiFailureContext(AiProvider provider, String model, String baseUrl) {

	String providerLabel() {
		return provider == AiProvider.OPENAI_COMPATIBLE ? "provedor" : provider.label();
	}
}
