package com.example.bouquet.account.adapter.web;

import com.example.bouquet.account.adapter.security.AccountPrincipal;
import com.example.bouquet.account.adapter.security.SessionAuthenticator;
import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.application.AccountService.AccountViolation;
import com.example.bouquet.account.application.AccountService.Check;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 二段階目の認証（OTP・OTP の初回登録・リカバリコード）
 *
 * <p>パスワードを確認済みの利用者（PRE_AUTH）だけが入れる。確認できたらロールの権限に差し替える。
 * 認証アプリの登録では、秘密鍵とリカバリコードを一度だけ見せる（リカバリコードは、以後は見られない）。
 */
@Controller
@PrimaryAdapter
public class OtpController {

    static final String ENROLL_SECRET = "otpEnrollSecret";
    private static final String ISSUER = "フレール・メモワール";

    private final AccountService accounts;
    private final SessionAuthenticator authenticator;

    public OtpController(AccountService accounts, SessionAuthenticator authenticator) {
        this.accounts = accounts;
        this.authenticator = authenticator;
    }

    @GetMapping("/login/otp")
    public String otpForm(@AuthenticationPrincipal AccountPrincipal principal) {
        return principal.otpEnabled() ? "account/otp" : "redirect:/login/otp/enroll";
    }

    @PostMapping("/login/otp")
    public String verifyOtp(@AuthenticationPrincipal AccountPrincipal principal, @RequestParam String code,
                            HttpServletRequest request, HttpServletResponse response, Model model) {
        Check check = accounts.verifyOtp(principal.accountId(), code.strip());
        return switch (check) {
            case OK -> {
                authenticator.complete(principal, request, response);
                yield "redirect:/";
            }
            case NOT_ENROLLED -> "redirect:/login/otp/enroll";
            case LOCKED -> failed(model, "account/otp", "アカウントがロックされています。しばらくしてからやり直すか、経営者に連絡してください");
            case WRONG -> failed(model, "account/otp", "認証コードが正しくありません");
        };
    }

    @GetMapping("/login/otp/enroll")
    public String enrollForm(@AuthenticationPrincipal AccountPrincipal principal, HttpSession session, Model model) {
        if (principal.otpEnabled()) {
            return "redirect:/login/otp";
        }
        showSecret(principal, session, model);
        return "account/otp-enroll";
    }

    @PostMapping("/login/otp/enroll")
    public String enroll(@AuthenticationPrincipal AccountPrincipal principal, @RequestParam String code,
                         HttpServletRequest request, HttpServletResponse response, Model model) {
        HttpSession session = request.getSession();
        String secret = (String) session.getAttribute(ENROLL_SECRET);
        if (secret == null) {
            return "redirect:/login/otp/enroll";
        }
        try {
            List<String> recoveryCodes = accounts.completeOtpEnrollment(principal.accountId(), secret, code.strip());
            session.removeAttribute(ENROLL_SECRET);
            authenticator.complete(new AccountPrincipal(principal.accountId(), principal.loginId(),
                    principal.role(), true), request, response);
            model.addAttribute("recoveryCodes", recoveryCodes);
            return "account/recovery-codes";
        } catch (AccountViolation e) {
            showSecret(principal, session, model);
            return failed(model, "account/otp-enroll", "認証コードが正しくありません。認証アプリに表示されるコードを入力してください");
        }
    }

    @GetMapping("/login/recovery")
    public String recoveryForm() {
        return "account/recovery";
    }

    @PostMapping("/login/recovery")
    public String useRecoveryCode(@AuthenticationPrincipal AccountPrincipal principal, @RequestParam String code,
                                  HttpServletRequest request, HttpServletResponse response, Model model) {
        Check check = accounts.useRecoveryCode(principal.accountId(), code.strip());
        return switch (check) {
            case OK -> {
                authenticator.complete(principal, request, response);
                yield "redirect:/";
            }
            case NOT_ENROLLED -> "redirect:/login/otp/enroll";
            case LOCKED -> failed(model, "account/recovery", "アカウントがロックされています。しばらくしてからやり直すか、経営者に連絡してください");
            case WRONG -> failed(model, "account/recovery", "リカバリコードが正しくありません");
        };
    }

    private void showSecret(AccountPrincipal principal, HttpSession session, Model model) {
        String secret = (String) session.getAttribute(ENROLL_SECRET);
        if (secret == null) {
            secret = accounts.beginOtpEnrollment();
            session.setAttribute(ENROLL_SECRET, secret);
        }
        model.addAttribute("secret", secret);
        model.addAttribute("otpauthUri", "otpauth://totp/" + encode(ISSUER) + ":" + encode(principal.loginId())
                + "?secret=" + secret + "&issuer=" + encode(ISSUER) + "&digits=6&period=30");
    }

    private static String failed(Model model, String view, String message) {
        model.addAttribute("error", message);
        return view;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
