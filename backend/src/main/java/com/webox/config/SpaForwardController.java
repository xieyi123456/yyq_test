package com.webox.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the bundled SPA for client-side routes when the frontend build is
 * deployed inside the jar (single-server mode). Dev mode uses the Vite server,
 * where these routes never reach the backend.
 */
@Controller
public class SpaForwardController {

    @GetMapping({"/", "/login", "/register", "/cart", "/checkout", "/orders", "/settings",
                 "/console", "/console/dashboard", "/console/dishes", "/console/dailymenu"})
    public String forward() {
        return "forward:/index.html";
    }
}
