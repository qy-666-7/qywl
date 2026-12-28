package com.logistics.blockchain.logisticsSystem.controller;

import com.logistics.blockchain.logisticsSystem.model.CommonResponse;
import com.logistics.blockchain.logisticsSystem.model.bo.UserActivateUserInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserDeactivateUserInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserGetRoleInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserGetUserInfoInputBO;
import com.logistics.blockchain.logisticsSystem.model.bo.UserRegisterInputBO;
import com.logistics.blockchain.logisticsSystem.service.UserService;
import com.logistics.blockchain.logisticsSystem.repository.UserRepository;
import com.logistics.blockchain.logisticsSystem.model.entity.UserEntity;
import org.fisco.bcos.sdk.transaction.model.dto.CallResponse;
import org.fisco.bcos.sdk.transaction.model.dto.TransactionResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.fisco.bcos.sdk.crypto.keypair.CryptoKeyPair;
import org.fisco.bcos.sdk.crypto.keypair.ECDSAKeyPair;
import org.springframework.data.redis.core.RedisTemplate;
import javax.servlet.http.HttpServletRequest;
import java.util.concurrent.TimeUnit;

import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * 用户管理控制器
 * 提供用户注册、激活、停用、查询等接口
 */
@RestController
@RequestMapping("/user")
public class UserController {
    private static final Logger logger = LoggerFactory.getLogger(UserController.class);


    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    /**
     * 获取所有用户列表接口 - 数据库版本
     */
    @GetMapping("/list")
    public CommonResponse getUserList() {
        try {
            List<UserEntity> userEntities = userRepository.findAll();
            List<Map<String, Object>> userList = new ArrayList<>();

            // 移除激活状态过滤，显示所有用户
            for (UserEntity userEntity : userEntities) {
                Map<String, Object> user = new HashMap<>();
                user.put("address", userEntity.getAddress());
                user.put("name", userEntity.getName());
                user.put("email", userEntity.getEmail());
                user.put("role", userEntity.getRole());
                user.put("isActive", userEntity.getIsActive());
                user.put("createdAt", userEntity.getCreatedAt().toString());
                userList.add(user);
            }

            return CommonResponse.ok(userList);
        } catch (Exception e) {
            return CommonResponse.fail("USER_LIST_ERROR", e);
        }
    }

    /**
     * 用户注册接口 - 数据库增强版（包含公钥存储）
     */
    @PostMapping("/register")
    public CommonResponse register(@RequestBody UserRegisterInputBO input) throws Exception {
        // 为每个用户生成新的密钥对
        CryptoKeyPair newUserKeyPair = new ECDSAKeyPair().generateKeyPair();
        String userAddress = newUserKeyPair.getAddress();
        String publicKey = newUserKeyPair.getHexPublicKey(); // 获取公钥
        System.out.println("为用户生成新地址：" + userAddress);
        System.out.println("用户公钥：" + publicKey);

        // 检查邮箱是否已被注册
        if (userRepository.existsByEmail(input.get_email())) {
            return CommonResponse.fail("EMAIL_ALREADY_EXISTS",
                    new Exception("该邮箱已被注册"));
        }

        // 使用新密钥对调用注册
        TransactionResponse response = userService.registerWithKeyPair(input, newUserKeyPair);

        try {
            // 保存到数据库（包含公钥）
            if (!userRepository.existsByAddress(userAddress)) {
                UserEntity userEntity = new UserEntity(
                        userAddress,
                        input.get_name(),
                        input.get_email(),
                        input.get_role().intValue(),
                        publicKey // 存储公钥
                );
                UserEntity savedUser = userRepository.save(userEntity);
                System.out.println("用户数据保存成功，ID: " + savedUser.getId());
            }

            Map<String, Object> result = new HashMap<>();
            result.put("userAddress", userAddress);
            result.put("transactionHash", response.getTransactionReceipt().getTransactionHash());
            result.put("privateKey", newUserKeyPair.getHexPrivateKey()); // 返回私钥给用户
            result.put("publicKey", publicKey); // 返回公钥
            result.put("importantNotes", Arrays.asList(
                    "请妥善保管此地址和对应的私钥",
                    "此地址是您在区块链网络中的唯一身份标识",
                    "私钥丢失将无法恢复账户",
                    "建议立即备份私钥到安全位置"
            ));

            return CommonResponse.ok(result);
        } catch (Exception e) {
            System.err.println("保存用户到数据库失败：" + e.getMessage());
            logger.error("保存用户到数据库失败", e);

            Map<String, Object> result = new HashMap<>();
            result.put("userAddress", userAddress);
            result.put("transactionHash", response.getTransactionReceipt().getTransactionHash());
            result.put("privateKey", newUserKeyPair.getHexPrivateKey());
            result.put("publicKey", publicKey);
            result.put("warning", "用户注册成功，但保存到数据库失败：" + e.getMessage());
            return CommonResponse.ok(result);
        }
    }

    /**
     * 从 Token 中获取私钥（唯一认证方式）
     */
    private String getPrivateKeyFromToken(HttpServletRequest request) {
        // 从 Authorization Header 获取 Token
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            logger.debug("未找到 Authorization Header 或格式不正确");
            return null;
        }

        String token = authorization.substring(7); // 移除 "Bearer " 前缀

        // 解析 Token 格式：SESSION_{userAddress}_{timestamp}
        if (!token.startsWith("SESSION_")) {
            logger.debug("Token 格式不正确：{}", token);
            return null;
        }

        String[] parts = token.split("_");
        if (parts.length < 3) {
            logger.debug("Token 结构不完整：{}", token);
            return null;
        }

        String userAddress = parts[1];

        // 验证 Token 是否有效
        String redisSessionKey = "user_session:" + userAddress;
        String storedToken = redisTemplate.opsForValue().get(redisSessionKey);

        if (!token.equals(storedToken)) {
            logger.debug("Token 无效或已过期");
            return null;
        }

        // 从 Redis 获取私钥
        String privateKeyKey = "user_private_key:" + userAddress;
        String privateKey = redisTemplate.opsForValue().get(privateKeyKey);

        if (privateKey != null && !privateKey.isEmpty()) {
            logger.info("✅ 从 Token 成功获取私钥，用户：{}", userAddress);
        } else {
            logger.warn("⚠️ Token 有效但私钥不存在，用户：{}", userAddress);
        }

        return privateKey;
    }

    /**
     * 激活用户接口 - 需要管理员权限
     */
    @PostMapping("/activate")
    public CommonResponse activateUser(@RequestBody Map<String, String> requestData,
                                       HttpServletRequest httpRequest) throws Exception {
        try {
            String userAddress = requestData.get("_user");
            if (userAddress == null || userAddress.isEmpty()) {
                return CommonResponse.fail("MISSING_USER_ADDRESS",
                        new Exception("缺少用户地址"));
            }

            // ⚠️ 从 Authorization Header 获取私钥
            String adminPrivateKey = getPrivateKeyFromToken(httpRequest);

            if (adminPrivateKey == null || adminPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY",
                        new Exception("未找到用户私钥，请先登录"));
            }

            // 构建输入对象
            UserActivateUserInputBO input = new UserActivateUserInputBO();
            input.set_user(userAddress);

            // 使用管理员私钥调用 activateUser
            TransactionResponse response = userService.activateUser(input, adminPrivateKey);

            // 同步更新数据库状态
            userRepository.findByAddress(userAddress).ifPresent(user -> {
                user.setIsActive(true);
                userRepository.save(user);
            });

            logger.info("管理员激活用户成功：{}", userAddress);
            return CommonResponse.ok(response);

        } catch (Exception e) {
            logger.error("激活用户失败：{}", e.getMessage(), e);
            return CommonResponse.fail("ACTIVATE_USER_FAILED", e);
        }
    }


    /**
     * 停用用户接口 - 需要管理员权限
     */
    @PostMapping("/deactivate")
    public CommonResponse deactivateUser(@RequestBody Map<String, String> requestData,
                                         HttpServletRequest httpRequest) throws Exception {
        try {
            String userAddress = requestData.get("_user");
            if (userAddress == null || userAddress.isEmpty()) {
                return CommonResponse.fail("MISSING_USER_ADDRESS",
                        new Exception("缺少用户地址"));
            }

            // 从 Authorization Header 获取私钥
            String adminPrivateKey = getPrivateKeyFromToken(httpRequest);

            if (adminPrivateKey == null || adminPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY",
                        new Exception("未找到用户私钥，请先登录"));
            }

            // 构建输入对象
            UserDeactivateUserInputBO input = new UserDeactivateUserInputBO();
            input.set_user(userAddress);

            // 使用管理员私钥调用 deactivateUser
            TransactionResponse response = userService.deactivateUser(input, adminPrivateKey);

            // 同步更新数据库状态
            userRepository.findByAddress(userAddress).ifPresent(user -> {
                user.setIsActive(false);
                userRepository.save(user);
            });

            logger.info("管理员停用用户成功：{}", userAddress);
            return CommonResponse.ok(response);

        } catch (Exception e) {
            logger.error("停用用户失败：{}", e.getMessage(), e);
            return CommonResponse.fail("DEACTIVATE_USER_FAILED", e);
        }
    }

    /**
     * 获取用户信息接口
     */
    @GetMapping("/info/{userAddress}")
    public CommonResponse getUserInfo(@PathVariable String userAddress,
                                      HttpServletRequest httpRequest) throws Exception {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(httpRequest);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY",
                        new Exception("未找到用户私钥，请先登录"));
            }

            UserGetUserInfoInputBO input = new UserGetUserInfoInputBO();
            input.set_user(userAddress);

            // 使用用户私钥调用合约
            CallResponse response = userService.getUserInfoWithKey(input, userPrivateKey);
            return CommonResponse.ok(response);
        } catch (Exception e) {
            logger.error("获取用户信息失败：{}", e.getMessage(), e);
            return CommonResponse.fail("GET_USER_INFO_FAILED", e);
        }
    }

    /**
     * 获取用户角色接口
     */
    @GetMapping("/role/{userAddress}")
    public CommonResponse getRole(@PathVariable String userAddress,
                                  HttpServletRequest httpRequest) throws Exception {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(httpRequest);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY",
                        new Exception("未找到用户私钥，请先登录"));
            }

            UserGetRoleInputBO input = new UserGetRoleInputBO();
            input.set_user(userAddress);

            // 使用用户私钥调用合约
            CallResponse response = userService.getRoleWithKey(input, userPrivateKey);
            return CommonResponse.ok(response);
        } catch (Exception e) {
            logger.error("获取用户角色失败：{}", e.getMessage(), e);
            return CommonResponse.fail("GET_ROLE_FAILED", e);
        }
    }

    /**
     * 用户登录接口 - Token 认证版本
     * 请求格式：
     * {
     *   "userAddress": "0x...",
     *   "privateKey": "..."
     * }
     */
    @PostMapping("/login")
    public CommonResponse login(@RequestBody Map<String, String> request) {
        try {
            String userAddress = request.get("userAddress");
            String privateKey = request.get("privateKey");

            if (userAddress == null || userAddress.isEmpty()) {
                return CommonResponse.fail("MISSING_PARAMETERS",
                        new Exception("缺少必要参数：userAddress"));
            }

            if (privateKey == null || privateKey.isEmpty()) {
                return CommonResponse.fail("MISSING_PRIVATE_KEY",
                        new Exception("缺少必要参数：privateKey"));
            }

            // 验证私钥格式
            if (!isValidPrivateKeyFormat(privateKey)) {
                return CommonResponse.fail("INVALID_PRIVATE_KEY",
                        new Exception("私钥格式不正确"));
            }

            // 验证私钥与地址是否匹配
            try {
                CryptoKeyPair keyPair = new ECDSAKeyPair().createKeyPair(privateKey);
                String derivedAddress = keyPair.getAddress();
                if (!derivedAddress.equalsIgnoreCase(userAddress)) {
                    logger.warn("私钥与地址不匹配：期望 {}, 实际 {}", userAddress, derivedAddress);
                    return CommonResponse.fail("PRIVATE_KEY_MISMATCH",
                            new Exception("私钥与地址不匹配"));
                }
            } catch (Exception e) {
                logger.error("私钥验证失败", e);
                return CommonResponse.fail("INVALID_PRIVATE_KEY",
                        new Exception("私钥验证失败：" + e.getMessage()));
            }

            // 检查用户是否已被停用
            Optional<UserEntity> userOpt = userRepository.findByAddress(userAddress);
            if (userOpt.isPresent() && (userOpt.get().getIsActive() == null || !userOpt.get().getIsActive())) {
                return CommonResponse.fail("USER_DEACTIVATED",
                        new Exception("该账户已被停用，无法登录"));
            }

            // 生成 Token 并存储到 Redis
            String token = "SESSION_" + userAddress + "_" + System.currentTimeMillis();

            // 存储 Token 到 Redis
            String redisSessionKey = "user_session:" + userAddress;
            redisTemplate.opsForValue().set(redisSessionKey, token, 3600, TimeUnit.SECONDS);

            // 存储私钥到 Redis（用于后续签名）
            String privateKeyKey = "user_private_key:" + userAddress;
            redisTemplate.opsForValue().set(privateKeyKey, privateKey, 3600, TimeUnit.SECONDS);

            // 构建响应
            Map<String, Object> result = new HashMap<>();
            result.put("message", "登录成功");
            result.put("userAddress", userAddress);
            result.put("token", token);
            result.put("expiresIn", 3600);
            result.put("tokenType", "Bearer");

            logger.info("用户 {} 登录成功，生成 Token: {}", userAddress, token.substring(0, 30) + "...");
            return CommonResponse.ok(result);

        } catch (Exception e) {
            logger.error("登录失败", e);
            return CommonResponse.fail("LOGIN_ERROR", e);
        }
    }

    /**
     * 验证私钥格式
     */
    private boolean isValidPrivateKeyFormat(String privateKey) {
        if (privateKey == null || privateKey.isEmpty()) {
            return false;
        }

        // 移除 0x 前缀
        String cleanKey = privateKey.startsWith("0x") ? privateKey.substring(2) : privateKey;

        // 检查长度（应该是 64 字符的十六进制）
        if (cleanKey.length() != 64) {
            return false;
        }

        // 检查是否为有效的十六进制
        return cleanKey.matches("[0-9a-fA-F]+");
    }

    /**
     * 检查用户会话状态（基于 Token）
     */
    @GetMapping("/session-status")
    public CommonResponse checkSessionStatus(HttpServletRequest request) {
        try {
            String authorization = request.getHeader("Authorization");
            if (authorization == null || !authorization.startsWith("Bearer ")) {
                return CommonResponse.fail("NO_TOKEN", new Exception("未提供访问令牌"));
            }

            String token = authorization.substring(7); // 移除 "Bearer " 前缀

            if (token.startsWith("SESSION_")) {
                String[] parts = token.split("_");
                if (parts.length >= 3) {
                    String userAddress = parts[1];
                    String sessionKey = "user_session:" + userAddress;
                    String storedToken = redisTemplate.opsForValue().get(sessionKey);

                    if (token.equals(storedToken)) {
                        Map<String, Object> result = new HashMap<>();
                        result.put("valid", true);
                        result.put("userAddress", userAddress);
                        return CommonResponse.ok(result);
                    }
                }
            }

            return CommonResponse.fail("INVALID_TOKEN", new Exception("无效的访问令牌"));
        } catch (Exception e) {
            logger.error("会话状态检查失败", e);
            return CommonResponse.fail("SESSION_CHECK_FAILED", e);
        }
    }

    /**
     * 用户登出（清除 Token）
     */
    @PostMapping("/logout")
    public CommonResponse logout(HttpServletRequest request) {
        try {
            String authorization = request.getHeader("Authorization");
            if (authorization != null && authorization.startsWith("Bearer ")) {
                String token = authorization.substring(7);
                if (token.startsWith("SESSION_")) {
                    String[] parts = token.split("_");
                    if (parts.length >= 3) {
                        String userAddress = parts[1];
                        String sessionKey = "user_session:" + userAddress;
                        String privateKeyKey = "user_private_key:" + userAddress;

                        // 从 Redis 删除 Token 和私钥
                        redisTemplate.delete(Arrays.asList(sessionKey, privateKeyKey));
                        logger.info("已清除用户 {} 的 Token 和私钥", userAddress);
                    }
                }
            }

            Map<String, Object> result = new HashMap<>();
            result.put("message", "登出成功");
            return CommonResponse.ok(result);
        } catch (Exception e) {
            logger.error("登出失败", e);
            return CommonResponse.fail("LOGOUT_FAILED", e);
        }
    }


}
