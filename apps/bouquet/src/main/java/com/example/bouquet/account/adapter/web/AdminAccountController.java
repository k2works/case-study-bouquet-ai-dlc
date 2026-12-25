package com.example.bouquet.account.adapter.web;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.application.AccountService.AccountViolation;
import com.example.bouquet.account.domain.model.account.Role;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Arrays;
import java.util.List;

/**
 * アカウントの管理（経営者）
 *
 * <p>スタッフのアカウントを作り、ロックの解除と OTP のリセット（認証アプリを失ったとき）を行う。
 * パスワードは、作った経営者にも後から見せない（初期パスワードは、本人に伝えて、本人が使う）。
 */
@Controller
@RequestMapping("/admin/accounts")
@PrimaryAdapter
public class AdminAccountController {

    private static final List<Role> STAFF_ROLES = Arrays.stream(Role.values()).filter(Role::isStaff).toList();

    private final AccountService accounts;

    public AdminAccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    /** スタッフのアカウントの入力。 */
    public static class StaffForm {
        private String loginId = "";
        private String password = "";
        private String role = "";

        public String getLoginId() { return loginId; }
        public void setLoginId(String loginId) { this.loginId = loginId; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }
    }

    @GetMapping
    public String list(Model model) {
        show(model, new StaffForm());
        return "account/admin-accounts";
    }

    @PostMapping
    public String create(@ModelAttribute("form") StaffForm form, BindingResult errors, Model model,
                         RedirectAttributes redirect) {
        Role role = STAFF_ROLES.stream().filter(r -> r.name().equals(form.getRole())).findFirst().orElse(null);
        if (role == null) {
            errors.rejectValue("role", "violation", "ロールを選んでください");
        } else {
            try {
                accounts.register(form.getLoginId(), form.getPassword(), role);
                redirect.addFlashAttribute("message", "アカウントを作成しました。初回のログインで、認証アプリを登録してもらいます");
                return "redirect:/admin/accounts";
            } catch (AccountViolation e) {
                if (errors.getFieldType(e.field()) != null) {
                    errors.rejectValue(e.field(), "violation", e.getMessage());
                } else {
                    errors.reject("violation", e.getMessage());
                }
            }
        }
        form.setPassword("");
        model.addAttribute("accounts", accounts.list());
        model.addAttribute("roles", STAFF_ROLES);
        return "account/admin-accounts";
    }

    @PostMapping("/{accountId}/unlock")
    public String unlock(@PathVariable long accountId, RedirectAttributes redirect) {
        accounts.unlock(accountId);
        redirect.addFlashAttribute("message", "ロックを解除しました");
        return "redirect:/admin/accounts";
    }

    @PostMapping("/{accountId}/reset-otp")
    public String resetOtp(@PathVariable long accountId, RedirectAttributes redirect) {
        accounts.resetOtp(accountId);
        redirect.addFlashAttribute("message", "OTP をリセットしました。次のログインで、認証アプリを登録し直してもらいます");
        return "redirect:/admin/accounts";
    }

    private void show(Model model, StaffForm form) {
        model.addAttribute("form", form);
        model.addAttribute("accounts", accounts.list());
        model.addAttribute("roles", STAFF_ROLES);
    }
}
