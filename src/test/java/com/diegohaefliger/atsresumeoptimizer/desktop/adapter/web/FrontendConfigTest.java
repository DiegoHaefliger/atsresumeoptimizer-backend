package com.diegohaefliger.atsresumeoptimizer.desktop.adapter.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

@SpringJUnitWebConfig(FrontendConfigTest.WebConfig.class)
@ActiveProfiles("desktop")
@TestPropertySource(properties = "app.desktop.frontend-location=classpath:/desktop-frontend/")
class FrontendConfigTest {

	private static final String NO_STORE = "no-store";
	private static final String IMMUTABLE = "max-age=31536000, public, immutable";

	@Autowired
	private WebApplicationContext context;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
	}

	@Test
	void indexIsNeverCachedSoANewVersionShowsUpRightAway() throws Exception {
		mockMvc.perform(get("/index.html"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, NO_STORE));
	}

	@Test
	void spaRouteFallsBackToIndexWithoutCache() throws Exception {
		mockMvc.perform(get("/vagas/123"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("index-abc123.js")))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, NO_STORE));
	}

	@Test
	void rootForwardsToIndex() throws Exception {
		mockMvc.perform(get("/")).andExpect(forwardedUrl("/index.html"));
	}

	@Test
	void hashedAssetIsCachedForever() throws Exception {
		mockMvc.perform(get("/assets/index-abc123.js"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, IMMUTABLE));
	}

	@Test
	void missingHashedAssetIsNotFoundInsteadOfIndex() throws Exception {
		mockMvc.perform(get("/assets/index-old999.js")).andExpect(status().isNotFound());
	}

	@Configuration
	@EnableWebMvc
	@Import(FrontendConfig.class)
	static class WebConfig {
	}
}
