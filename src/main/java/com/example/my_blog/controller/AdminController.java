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
        model.addAttribute("categories", adminService.getAllCategories());
        model.addAttribute("users", adminService.getAllUsers());
        model.addAttribute("boards", adminService.getAllBoards());
        model.addAttribute("replies", adminService.getAllReplies());
        return "admin/dashboard";
    }
}
