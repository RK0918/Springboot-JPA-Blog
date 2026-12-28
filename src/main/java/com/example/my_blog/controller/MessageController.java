package com.example.my_blog.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class MessageController {

    @GetMapping("/messages")
    public String inbox(
            @RequestParam(defaultValue = "received") String tab,
            @RequestParam(required = false) String to,
            Model model) {
        String normalizedTab = ("sent".equals(tab) || "compose".equals(tab)) ? tab : "received";
        model.addAttribute("initialTab", normalizedTab);
        model.addAttribute("initialTo", to != null ? to.trim() : "");
        return "message/inbox";
    }
}
