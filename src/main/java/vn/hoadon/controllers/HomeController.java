package vn.hoadon.controllers;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    @GetMapping({
            "/",
            "/home",
            "/lookup-invoice",
            "/auth/**",
            "/register/**",
            "/form-invoice/**",
            "/invoice/**",
            "/invoice-packages/**",
            "/stock-issue/**",
            "/error-message/**",
            "/imports/**",
            "/categories/**",
            "/reports/**",
            "/email/**",
            "/setting/**",
            "/administrator/**"
    })
    public String home() {
        return "forward:/index.html";
    }

    @GetMapping("/favicon.ico")
    public String favicon() {
        return "redirect:/favicon.svg";
    }
}
