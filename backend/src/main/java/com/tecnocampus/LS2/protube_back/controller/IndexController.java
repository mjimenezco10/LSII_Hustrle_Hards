package com.tecnocampus.LS2.protube_back.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the client-side routes of the SPA in the production jar.
 */
@Controller
public class IndexController {

    /**
     * Production jar ({@code mvn -Pprod}): the built frontend is copied to {@code static/} and served by
     * {@code MvcConfig}, but a client-side route such as /login or /videos/3 is not a file, so opening or reloading it
     * is forwarded to {@code index.html} and React Router shows the page. With Docker nginx does the same
     * ({@code try_files}) and this controller is not reached. Keep in sync with the routes of frontend/src/App.tsx.
     */
    @GetMapping({"", "/", "/login", "/settings", "/upload", "/analytics", "/favourites", "/subscriptions",
            "/profile/{name}", "/videos/{id}", "/videos/{id}/edit"})
    public String home() {
        return "forward:/index.html";
    }
}
