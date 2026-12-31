package com.mall.controller;

import com.mall.common.Result;
import com.mall.entity.Customer;
import com.mall.service.CustomerService;
import com.mall.service.FileStorageService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * 客户注册、登录、个人信息与历史订单。
 * 除 register/login 外均需客户 token（由 CustomerInterceptor 校验）。
 */
@RestController
@RequestMapping("/api/customer")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;
    private final FileStorageService fileStorageService;

    @PostMapping("/register")
    public Result<Map<String, Object>> register(@Valid @RequestBody RegisterReq req) {
        Customer c = customerService.register(req.username(), req.password(), req.phone(), req.defaultAddress());
        return Result.ok(Map.of("id", c.getId(), "username", c.getUsername()));
    }

    @PostMapping("/login")
    public Result<Map<String, String>> login(@Valid @RequestBody LoginReq req) {
        String token = customerService.login(req.username(), req.password());
        return Result.ok(Map.of("token", token));
    }

    /**
     * 发送手机号登录验证码。
     * Agent+ 场景下智能体按手机号隐形建号，顾客凭同一手机号在此登录即可看到订单。
     */
    @PostMapping("/send-code")
    public Result<Map<String, String>> sendCode(@Valid @RequestBody PhoneReq req) {
        String code = customerService.sendCode(req.phone());
        return Result.ok(Map.of("code", code, "message", "验证码已生成（课程环境直接返回）"));
    }

    /** 手机号 + 验证码登录；号码未注册则自动建号 */
    @PostMapping("/login-by-phone")
    public Result<Map<String, String>> loginByPhone(@Valid @RequestBody PhoneLoginReq req) {
        String token = customerService.loginByPhone(req.phone(), req.code());
        return Result.ok(Map.of("token", token));
    }

    @GetMapping("/me")
    public Result<Customer> me(@RequestAttribute("customerId") Long customerId) {
        return Result.ok(customerService.get(customerId));
    }

    /** 客户上传图片（售后申请的问题图片等） */
    @PostMapping("/upload")
    public Result<String> upload(@RequestParam("file") MultipartFile file) {
        return Result.ok(fileStorageService.upload(file));
    }

    public record RegisterReq(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空")
            @Size(min = 6, max = 30, message = "密码长度需在 6-30 位之间") String password,
            @NotBlank(message = "联系电话不能为空") String phone,
            String defaultAddress
    ) {
    }

    public record LoginReq(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空") String password
    ) {
    }

    public record PhoneReq(
            @NotBlank(message = "手机号不能为空") String phone
    ) {
    }

    public record PhoneLoginReq(
            @NotBlank(message = "手机号不能为空") String phone,
            @NotBlank(message = "验证码不能为空") String code
    ) {
    }
}
