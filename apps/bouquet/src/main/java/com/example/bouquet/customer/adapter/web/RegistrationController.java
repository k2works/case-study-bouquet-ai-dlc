package com.example.bouquet.customer.adapter.web;

import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.customer.application.CustomerService.CustomerViolation;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * 得意先の会員登録
 *
 * <p>氏名・ログイン ID・パスワードで登録する。登録後は、ログインして OTP（認証アプリ）を登録する（ADR-0007）。
 */
@Controller
@RequestMapping("/register")
@PrimaryAdapter
public class RegistrationController {

    private final CustomerService customers;

    public RegistrationController(CustomerService customers) {
        this.customers = customers;
    }

    @GetMapping
    public String form(Model model) {
        model.addAttribute("form", new RegistrationForm());
        return "customer/register";
    }

    @PostMapping
    public String register(@ModelAttribute("form") RegistrationForm form, BindingResult errors, Model model) {
        try {
            customers.register(form.getName(), form.getLoginId(), form.getPassword(), form.getContact());
        } catch (CustomerViolation e) {
            form.setPassword("");
            if (errors.getFieldType(e.field()) != null) {
                errors.rejectValue(e.field(), "violation", e.getMessage());
            } else {
                errors.reject("violation", e.getMessage());
            }
            return "customer/register";
        }
        return "redirect:/login?registered";
    }
}
