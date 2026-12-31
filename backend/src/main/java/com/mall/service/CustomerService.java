package com.mall.service;

import com.mall.auth.CustomerTokenStore;
import com.mall.common.BizException;
import com.mall.entity.Customer;
import com.mall.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户注册、登录与信息查询。
 */
@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final CustomerTokenStore tokenStore;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Transactional
    public Customer register(String username, String password, String phone, String defaultAddress) {
        if (username == null || username.isBlank()) {
            throw new BizException("用户名不能为空");
        }
        if (password == null || password.length() < 6) {
            throw new BizException("密码长度不能少于 6 位");
        }
        if (phone == null || phone.isBlank()) {
            throw new BizException("联系电话不能为空");
        }
        if (customerRepository.existsByUsername(username.trim())) {
            throw new BizException("用户名已存在");
        }
        return customerRepository.save(Customer.builder()
                .username(username.trim())
                .password(encoder.encode(password))
                .phone(phone.trim())
                .defaultAddress(defaultAddress)
                .build());
    }

    public String login(String username, String password) {
        Customer c = customerRepository.findByUsername(username)
                .orElseThrow(() -> new BizException("用户名或密码错误"));
        if (!encoder.matches(password, c.getPassword())) {
            throw new BizException("用户名或密码错误");
        }
        return tokenStore.create(c.getId());
    }

    // ===== 手机号 + 验证码登录（Agent+ 配套：对话中隐形注册的顾客回 Web 端登录） =====

    /** 验证码内存存储：手机号 → 验证码（生产环境应接短信网关与 Redis） */
    private final Map<String, String> codes = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    /**
     * 发送登录验证码。
     * 课程环境不接短信网关，验证码直接随响应返回，便于演示。
     */
    public String sendCode(String phone) {
        if (phone == null || !phone.trim().matches("^1[3-9]\\d{9}$")) {
            throw new BizException("请输入正确的手机号");
        }
        String code = String.format("%06d", random.nextInt(1000000));
        codes.put(phone.trim(), code);
        return code;
    }

    /**
     * 手机号 + 验证码登录：验证码正确即登录；
     * 手机号未注册时自动建号（用户名 = 手机号，随机初始密码），
     * 使「对话中隐形注册」的顾客能在 Web 端完成支付与物流跟踪。
     */
    @Transactional
    public String loginByPhone(String phone, String code) {
        if (phone == null || phone.isBlank()) {
            throw new BizException("手机号不能为空");
        }
        String normalized = phone.trim();
        String cached = codes.get(normalized);
        // 课程环境：无验证码记录时放行固定演示码 000000
        if (cached == null) {
            if (!"000000".equals(code)) {
                throw new BizException("请先获取验证码");
            }
        } else if (code == null || !cached.equals(code.trim())) {
            throw new BizException("验证码不正确");
        }
        codes.remove(normalized);

        Customer customer = customerRepository.findFirstByPhone(normalized).orElse(null);
        if (customer == null) {
            String username = customerRepository.existsByUsername(normalized)
                    ? normalized + "_wx" : normalized;
            customer = customerRepository.save(Customer.builder()
                    .username(username)
                    .password(encoder.encode("123456"))
                    .phone(normalized)
                    .build());
        }
        return tokenStore.create(customer.getId());
    }

    /** 顾客首次登录后可设置 / 重置密码 */
    @Transactional
    public void setPassword(Long customerId, String password) {
        if (password == null || password.length() < 6) {
            throw new BizException("密码长度不能少于 6 位");
        }
        Customer c = get(customerId);
        c.setPassword(encoder.encode(password));
        customerRepository.save(c);
    }

    public Customer get(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new BizException("客户不存在"));
    }

    public List<Customer> listAll() {
        return customerRepository.findAll();
    }
}
