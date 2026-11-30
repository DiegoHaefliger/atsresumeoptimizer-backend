package com.diegohaefliger.atsresumeoptimizer.desktop.adapter.web;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

@Configuration
@Profile("desktop")
class FrontendConfig implements WebMvcConfigurer {

	private static final String HASHED_ASSETS = "assets/";
	private static final Duration HASHED_ASSETS_MAX_AGE = Duration.ofDays(365);

	private final String frontendLocation;

	FrontendConfig(@Value("${app.desktop.frontend-location}") String frontendLocation) {
		this.frontendLocation = frontendLocation;
	}

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		// O Vite troca o nome dos arquivos de assets/ a cada build; o index.html que aponta para eles não pode ficar em cache.
		registry.addResourceHandler("/" + HASHED_ASSETS + "**")
				.addResourceLocations(frontendLocation + HASHED_ASSETS)
				.setCacheControl(CacheControl.maxAge(HASHED_ASSETS_MAX_AGE).cachePublic().immutable())
				.resourceChain(true)
				.addResolver(new PathResourceResolver());
		registry.addResourceHandler("/**")
				.addResourceLocations(frontendLocation)
				.setCacheControl(CacheControl.noStore())
				.resourceChain(true)
				.addResolver(new SpaResourceResolver());
	}

	@Override
	public void addViewControllers(ViewControllerRegistry registry) {
		registry.addViewController("/").setViewName("forward:/index.html");
	}
}
