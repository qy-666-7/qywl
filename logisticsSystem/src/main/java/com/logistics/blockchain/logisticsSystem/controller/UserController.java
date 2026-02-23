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
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import javax.servlet.http.HttpServletRequest;
import java.util.concurrent.TimeUnit;
import org.fisco.bcos.sdk.crypto.signature.SignatureResult;
import org.fisco.bcos.sdk.crypto.signature.ECDSASignature;
import org.fisco.bcos.sdk.crypto.CryptoSuite;
import org.fisco.bcos.sdk.crypto.hash.Keccak256;
import org.fisco.bcos.sdk.utils.Numeric;
import org.web3j.crypto.Hash;
import org.web3j.crypto.Keys;
import org.web3j.crypto.Sign;
import java.math.BigInteger;
import java.util.*;

class LoginRequest {
    private String userAddress;
    private String privateKey;
    private String signature;
    private String challenge;

    // getters and setters
    public String getUserAddress() { return userAddress; }
    public void setUserAddress(String userAddress) { this.userAddress = userAddress; }
    public String getPrivateKey() { return privateKey; }
    public void setPrivateKey(String privateKey) { this.privateKey = privateKey; }
    public String getSignature() { return signature; }
    public void setSignature(String signature) { this.signature = signature; }
    public String getChallenge() { return challenge; }
    public void setChallenge(String challenge) { this.challenge = challenge; }
}

/**
 * 用户管理控制器
 * 提供用户注册、激活、停用、查询等接口
 */
@RestController
@RequestMapping("/user")
public class UserController {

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
    public CommonResponse getUserList() throws Exception {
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
        System.out.println("为用户生成新地址: " + userAddress);
        System.out.println("用户公钥: " + publicKey);

        // 使用新密钥对调用注册
        TransactionResponse response = userService.registerWithKeyPair(input, newUserKeyPair);

        try {
            // 保存到数据库（包含公钥）
            if (!userRepository.existsByAddress(userAddress)) {
                UserEntity userEntity = new UserEntity(
                        userAddress,
                        input.get_name(),
                        input.get_email(),
                        (Integer) input.get_role().intValue(),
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
            System.err.println("保存用户到数据库失败: " + e.getMessage());
            e.printStackTrace();

            Map<String, Object> result = new HashMap<>();
            result.put("userAddress", userAddress);
            result.put("transactionHash", response.getTransactionReceipt().getTransactionHash());
            result.put("privateKey", newUserKeyPair.getHexPrivateKey());
            result.put("publicKey", publicKey);
            result.put("warning", "用户注册成功，但保存到数据库失败: " + e.getMessage());
            return CommonResponse.ok(result);
        }
    }

    /**
     * 激活用户接口
     */
    @PostMapping("/activate")
    public CommonResponse activateUser(@RequestBody UserActivateUserInputBO input) throws Exception {
        TransactionResponse response = userService.activateUser(input);

        try {
            // 同时更新数据库中的用户状态
            Optional<UserEntity> userOptional = userRepository.findByAddress(input.get_user());
            if (userOptional.isPresent()) {
                UserEntity userEntity = userOptional.get();
                userEntity.setIsActive(true);
                userEntity.preUpdate(); // 更新updatedAt字段
                userRepository.save(userEntity);
            }
        } catch (Exception e) {
            System.err.println("更新数据库用户状态失败: " + e.getMessage());
            // 即使数据库更新失败，也要返回区块链操作成功的结果
        }

        return CommonResponse.ok(response);
    }

    /**
     * 停用用户接口
     */
    @PostMapping("/deactivate")
    public CommonResponse deactivateUser(@RequestBody UserDeactivateUserInputBO input) throws Exception {
        TransactionResponse response = userService.deactivateUser(input);

        try {
            // 同时更新数据库中的用户状态
            Optional<UserEntity> userOptional = userRepository.findByAddress(input.get_user());
            if (userOptional.isPresent()) {
                UserEntity userEntity = userOptional.get();
                userEntity.setIsActive(false);
                userEntity.preUpdate(); // 更新updatedAt字段
                userRepository.save(userEntity);
            }
        } catch (Exception e) {
            System.err.println("更新数据库用户状态失败: " + e.getMessage());
            // 即使数据库更新失败，也要返回区块链操作成功的结果
        }

        return CommonResponse.ok(response);
    }

    /**
     * 获取用户信息接口
     */
    @GetMapping("/info/{userAddress}")
    public CommonResponse getUserInfo(@PathVariable String userAddress) throws Exception {
        UserGetUserInfoInputBO input = new UserGetUserInfoInputBO();
        input.set_user(userAddress);
        CallResponse response = userService.getUserInfo(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取用户角色接口
     */
    @GetMapping("/role/{userAddress}")
    public CommonResponse getRole(@PathVariable String userAddress) throws Exception {
        UserGetRoleInputBO input = new UserGetRoleInputBO();
        input.set_user(userAddress);
        CallResponse response = userService.getRole(input);
        return CommonResponse.ok(response);
    }

    /**
     * 用户登录接口 - 存储用户私钥
     */
    @PostMapping("/login")
    public CommonResponse login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) throws Exception {
        try {
            // 获取用户地址和私钥
            String userAddress = request.getUserAddress();
            String privateKey = request.getPrivateKey();

            if (userAddress == null || privateKey == null) {
                return CommonResponse.fail("MISSING_PARAMETERS",
                        new Exception("缺少必要参数：userAddress或privateKey"));
            }

            // 验证私钥是否有效（简单验证）
            if (privateKey.length() != 64 && !privateKey.startsWith("0x")) {
                return CommonResponse.fail("INVALID_PRIVATE_KEY",
                        new Exception("私钥格式不正确"));
            }

            // 登录成功后存储用户私钥
            String sessionId = httpRequest.getSession().getId();
            userService.storeUserKey(sessionId, privateKey);

            // 生成会话令牌
            String sessionToken = "SESSION_" + userAddress + "_" + System.currentTimeMillis();

            Map<String, Object> result = new HashMap<>();
            result.put("message", "登录成功");
            result.put("userAddress", userAddress);
            result.put("sessionId", sessionId);
            result.put("token", sessionToken);

            return CommonResponse.ok(result);

        } catch (Exception e) {
            return CommonResponse.fail("LOGIN_ERROR", e);
        }
    }

    @GetMapping("/challenge/{userAddress}")
    public CommonResponse generateChallenge(@PathVariable String userAddress) throws Exception {
        try {
            // 生成唯一的挑战消息
            String challenge = "LOGIN_CHALLENGE_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString();

            // 存储到Redis，设置5分钟过期
            String redisKey = "login_challenge:" + userAddress;
            redisTemplate.opsForValue().set(redisKey, challenge, 300, TimeUnit.SECONDS);

            Map<String, Object> result = new HashMap<>();
            result.put("challenge", challenge);
            result.put("expiresIn", 300); // 过期时间秒数

            System.out.println("为用户 " + userAddress + " 生成登录挑战: " + challenge);
            return CommonResponse.ok(result);
        } catch (Exception e) {
            System.err.println("生成挑战失败: " + e.getMessage());
            return CommonResponse.fail("GENERATE_CHALLENGE_FAILED", e);
        }
    }

    /**
     * 基于签名的登录验证
     */
    @PostMapping("/login-with-signature")
    public CommonResponse loginWithSignature(@RequestBody Map<String, String> request, HttpServletRequest httpRequest) throws Exception {
        try {
            String userAddress = request.get("userAddress");
            String signature = request.get("signature");

            if (userAddress == null || signature == null) {
                return CommonResponse.fail("MISSING_PARAMETERS",
                        new Exception("缺少必要参数：userAddress或signature"));
            }

            // 从Redis获取挑战消息
            String redisKey = "login_challenge:" + userAddress;
            String challenge = redisTemplate.opsForValue().get(redisKey);

            if (challenge == null) {
                return CommonResponse.fail("CHALLENGE_EXPIRED",
                        new Exception("挑战已过期或不存在"));
            }

            // 验证签名
            if (verifyECDSASignature(challenge, signature, userAddress)) {
                // 清除已使用的挑战
                redisTemplate.delete(redisKey);

                // 生成会话令牌
                String sessionToken = "SESSION_" + userAddress + "_" + System.currentTimeMillis();
                String sessionKey = "user_session:" + userAddress;
                redisTemplate.opsForValue().set(sessionKey, sessionToken, 3600, TimeUnit.SECONDS);

                // 存储用户私钥到内存中（临时解决方案）
                String sessionId = httpRequest.getSession().getId();
                // 这里需要从前端获取私钥，暂时用地址作为标识
                userService.storeUserKey(sessionId, "TEMP_PRIVATE_KEY_" + userAddress);

                // 获取用户基本信息
                Optional<UserEntity> userOptional = userRepository.findByAddress(userAddress);
                Map<String, Object> userInfo = new HashMap<>();

                if (userOptional.isPresent()) {
                    UserEntity user = userOptional.get();
                    userInfo.put("address", user.getAddress());
                    userInfo.put("name", user.getName());
                    userInfo.put("email", user.getEmail());
                    userInfo.put("role", user.getRole());
                    userInfo.put("isActive", user.getIsActive());
                }

                Map<String, Object> result = new HashMap<>();
                result.put("token", sessionToken);
                result.put("userInfo", userInfo);
                result.put("expiresIn", 3600);
                result.put("sessionId", sessionId);

                System.out.println("用户 " + userAddress + " 签名登录成功，SessionId: " + sessionId);
                return CommonResponse.ok(result);
            } else {
                return CommonResponse.fail("INVALID_SIGNATURE", new Exception("签名验证失败"));
            }
        } catch (Exception e) {
            System.err.println("签名登录失败: " + e.getMessage());
            return CommonResponse.fail("LOGIN_FAILED", e);
        }
    }

    /**
     * 验证ECDSA签名 - 使用web3j库的签名恢复功能（严格验证版）
     */
    private boolean verifyECDSASignature(String message, String signature, String address) {
        try {
            System.out.println("=== 签名验证详细调试信息 ===");
            System.out.println("用户地址: " + address);
            System.out.println("挑战消息: " + message);
            System.out.println("签名数据: " + signature);
            System.out.println("签名长度: " + signature.length());

            // 1. 签名格式验证
            if (!isValidSignatureFormat(signature)) {
                System.err.println("❌ 签名格式验证失败");
                return false;
            }
            System.out.println("✅ 签名格式验证通过");

            // 2. 计算消息哈希
            byte[] messageHash = Hash.sha3(message.getBytes());
            System.out.println("消息哈希: " + org.web3j.utils.Numeric.toHexString(messageHash));

            // 3. 解析签名数据
            String cleanSignature = signature.startsWith("0x") ? signature.substring(2) : signature;
            byte[] signatureBytes = org.web3j.utils.Numeric.hexStringToByteArray(cleanSignature);
            System.out.println("签名原始字节长度: " + signatureBytes.length);

            // 4. 解析 v, r, s 值
            byte v = signatureBytes[64];
            byte[] r = Arrays.copyOfRange(signatureBytes, 0, 32);
            byte[] s = Arrays.copyOfRange(signatureBytes, 32, 64);

            System.out.println("v值: " + v);
            System.out.println("r值: " + org.web3j.utils.Numeric.toHexString(r));
            System.out.println("s值: " + org.web3j.utils.Numeric.toHexString(s));

            Sign.SignatureData signatureData = new Sign.SignatureData(v, r, s);

            // 5. 公钥恢复
            BigInteger publicKeyRecovered;
            try {
                publicKeyRecovered = Sign.signedMessageHashToKey(messageHash, signatureData);
                System.out.println("✅ 公钥恢复成功");
                System.out.println("恢复的公钥: " + publicKeyRecovered.toString(16));
            } catch (Exception e) {
                System.err.println("❌ 公钥恢复失败: " + e.getMessage());
                e.printStackTrace();
                return false;
            }

            // 6. 地址生成和验证
            String addressRecovered = "0x" + Keys.getAddress(publicKeyRecovered);
            System.out.println("恢复的地址: " + addressRecovered);
            System.out.println("提供的地址: " + address);

            boolean isValid = addressRecovered.equalsIgnoreCase(address);
            System.out.println("地址匹配结果: " + isValid);
            System.out.println("=== 验证结束 ===\n");

            return isValid;

        } catch (Exception e) {
            System.err.println("❌ 签名验证异常: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 严格的签名格式验证
     */
    private boolean isValidSignatureFormat(String signature) {
        try {
            // 检查是否为有效的十六进制字符串
            String cleanSignature = signature.startsWith("0x") ? signature.substring(2) : signature;

            if (!cleanSignature.matches("[0-9a-fA-F]+")) {
                System.err.println("签名包含非法字符");
                return false;
            }

            // 检查长度（ECDSA签名通常是130字符，即65字节的十六进制表示）
            if (cleanSignature.length() != 130) {
                System.err.println("签名长度不正确: " + cleanSignature.length() + " 字符，期望130字符");
                return false;
            }

            // 检查v值范围（应该在27-30之间，或者0-3之间）
            byte[] signatureBytes = org.web3j.utils.Numeric.hexStringToByteArray(cleanSignature);
            byte v = signatureBytes[64];

            if (!(v >= 27 && v <= 30) && !(v >= 0 && v <= 3)) {
                System.err.println("签名v值不在有效范围内: " + v);
                return false;
            }

            return true;
        } catch (Exception e) {
            System.err.println("签名格式验证异常: " + e.getMessage());
            return false;
        }
    }

    /**
     * 检查用户会话状态
     */
    @GetMapping("/session-status")
    public CommonResponse checkSessionStatus(HttpServletRequest request) throws Exception {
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
            return CommonResponse.fail("SESSION_CHECK_FAILED", e);
        }
    }

    /**
     * 用户登出
     */
    @PostMapping("/logout")
    public CommonResponse logout(HttpServletRequest request) throws Exception {
        try {
            String authorization = request.getHeader("Authorization");
            if (authorization != null && authorization.startsWith("Bearer ")) {
                String token = authorization.substring(7);
                if (token.startsWith("SESSION_")) {
                    String[] parts = token.split("_");
                    if (parts.length >= 3) {
                        String userAddress = parts[1];
                        String sessionKey = "user_session:" + userAddress;
                        redisTemplate.delete(sessionKey);

                        // 同时清除内存中的私钥
                        String sessionId = request.getSession().getId();
                        userService.removeUserKey(sessionId);
                    }
                }
            }

            Map<String, Object> result = new HashMap<>();
            result.put("message", "登出成功");
            return CommonResponse.ok(result);
        } catch (Exception e) {
            return CommonResponse.fail("LOGOUT_FAILED", e);
        }
    }
}
