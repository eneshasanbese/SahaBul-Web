package com.sahabul.config;

import java.io.IOException;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/** Web arayüzünü sunar. Dosyaları {@code web/} klasöründeki React projesinin derlenmesiyle oluşur. */
@Configuration
public class WebPageConfig implements WebMvcConfigurer {

	private final String location;

	public WebPageConfig(@Value("${app.web.location}") String location) {
		this.location = location;
	}

	/** Dosya sunucusu boş adresi karşılamaz; ana adres sayfaya buradan yönlendirilir. */
	@Override
	public void addViewControllers(ViewControllerRegistry registry) {
		registry.addViewController("/").setViewName("forward:/index.html");
	}

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		// Adında içeriğinin özeti vardır; içerik değişince adı da değişir, bu yüzden uzun süre saklanabilir
		registry.addResourceHandler("/assets/**")
				.addResourceLocations(location + "assets/")
				.setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
		registry.addResourceHandler("/**")
				.addResourceLocations(location)
				.setCacheControl(CacheControl.noCache())
				.resourceChain(false)
				.addResolver(new PageResolver());
	}

	/** Dosya olmayan adres bir sayfadır; hangi sayfanın açılacağını tarayıcıdaki React kodu seçer. */
	private static class PageResolver extends PathResourceResolver {

		@Override
		protected Resource getResource(String path, Resource location) throws IOException {
			Resource file = super.getResource(path, location);
			boolean page = !path.contains(".") && !path.startsWith("api/");
			return file == null && page ? super.getResource("index.html", location) : file;
		}

	}

}
