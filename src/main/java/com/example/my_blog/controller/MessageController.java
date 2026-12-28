package com.example.my_blog.controller;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;

    @GetMapping("/messages")
    public String inbox(
            @RequestParam(defaultValue = "threads") String tab,
            @RequestParam(required = false) String to,
            Model model) {
        String normalizedTab = ("compose".equals(tab)) ? "compose" : "threads";
        model.addAttribute("initialTab", normalizedTab);
        model.addAttribute("initialTo", to != null ? to.trim() : "");
        return "message/inbox";
    }

    @GetMapping("/messages/thread/{peerId}")
    public String thread(
            @PathVariable int peerId,
            @AuthenticationPrincipal PrincipalDetail principal,
            Model model) {
        if (principal != null && peerId == principal.getUser().getId()) {
            return "redirect:/messages";
        }
        String peerName;
        try {
            peerName = messageService.resolvePeerName(peerId);
        } catch (IllegalArgumentException e) {
            return "redirect:/messages";
        }
        model.addAttribute("peerId", Math.max(0, peerId));
        model.addAttribute("peerName", peerName);
        model.addAttribute("canSend", peerId > 0);
        return "message/thread";
    }
}
