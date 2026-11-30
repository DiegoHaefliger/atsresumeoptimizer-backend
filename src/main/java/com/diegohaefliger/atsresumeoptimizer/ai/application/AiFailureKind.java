package com.diegohaefliger.atsresumeoptimizer.ai.application;

public enum AiFailureKind {
	NO_CREDIT,
	RATE_LIMIT,
	INVALID_MODEL,
	INVALID_KEY,
	INVALID_BASE_URL,
	PERMISSION_DENIED,
	TIMEOUT,
	UNREACHABLE,
	PROVIDER_UNAVAILABLE,
	UNKNOWN
}
