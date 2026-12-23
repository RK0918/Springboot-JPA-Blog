package com.example.my_blog.controller;

import com.example.my_blog.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/admin")
    public String dashboard(Model model) {
        model.addAttribute("categories", adminService.전체카테고리목록());
        model.addAttribute("users", adminService.전체유저목록());
        model.addAttribute("boards", adminService.전체게시글목록());
        model.addAttribute("replies", adminService.전체댓글목록());
        return "admin/dashboard";
    }
}
