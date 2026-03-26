package com.example.smartsheetui.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class RootController {

    // Explicitly allow backend APIs to bypass React
    @RequestMapping({ "/api/**", "/auth/**" })
    public void apiPaths() {
        // Let Spring handle these normally
    }

    // Serve React for ANY non-file, non-API request
    @GetMapping(value = {
            "/",                        // root
            "/{path:[^\\.]+}",          // no dots → not a file
            "/**/{path:[^\\.]+}"        // nested paths without dots
    })
    public String forwardSPA() {
        return "forward:/index.html";
    }
}