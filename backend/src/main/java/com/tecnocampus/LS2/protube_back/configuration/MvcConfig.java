package com.tecnocampus.LS2.protube_back.configuration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tecnocampus.LS2.protube_back.storage.StorageConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.validation.Validator;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.servlet.config.annotation.*;
import org.springframework.web.servlet.view.InternalResourceViewResolver;

import java.util.List;

@Configuration
@EnableWebMvc
public class MvcConfig implements WebMvcConfigurer {

    private static final Logger LOG =
            LoggerFactory.getLogger(MvcConfig.class);

    @Autowired
    private Environment env;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MessageSource messageSource;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // With the S3 storage MediaRedirectController sends /media/** to the bucket instead
        if (!"s3".equals(env.getProperty(StorageConfig.TYPE_PROPERTY))) {
            registry
               .addResourceHandler("/media/**")
               .addResourceLocations(
                       String.format("file:%s", env.getProperty("pro_tube.store.dir")));
        }

        registry.addResourceHandler("/**")
           .addResourceLocations("classpath:/static/", "classpath:/public/",
                        "classpath:/resources/",
                        "classpath:/META-INF/resources/")
           .setCachePeriod(3600);
    }

    /**
     * Resolves {@code forward:/index.html} of IndexController (the SPA routes of the production jar). Spring MVC only
     * adds this resolver by itself when there is no other ViewResolver, and Spring Boot's error handling registers one.
     */
    @Override
    public void configureViewResolvers(ViewResolverRegistry registry) {
        registry.viewResolver(new InternalResourceViewResolver());
    }

    /**
     * {@code @EnableWebMvc} turns off Spring Boot's MVC auto-configuration, so the JSON converter would use a plain
     * ObjectMapper and write dates as numbers. Use Spring Boot's ObjectMapper instead: dates as ISO-8601 strings.
     */
    @Override
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        converters.stream()
                .filter(MappingJackson2HttpMessageConverter.class::isInstance)
                .map(MappingJackson2HttpMessageConverter.class::cast)
                .forEach(converter -> converter.setObjectMapper(objectMapper));
    }

    /**
     * In development the frontend (port 5173) calls the API on another origin. Spring only allows GET, HEAD and POST
     * by default, so PUT (US-07) and DELETE are listed too; with Docker nginx serves both on the same origin.
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] allowedOrigins = env.getProperty("pro_tube.cors.allowed-origins", String[].class);
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "HEAD", "POST", "PUT", "DELETE");
        registry.addMapping("/auth/**")
                .allowedOrigins(allowedOrigins);
    }

    /**
     * i18n: validation messages such as {@code "{validation.title.required}"} are read from messages*.properties in
     * the language of the request. Used for @Valid bodies and for constraints on @RequestParam values.
     */
    @Override
    public Validator getValidator() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.setValidationMessageSource(messageSource);
        return validator;
    }
}
