package com.logistics.blockchain.logisticsSystem.controller;

import com.logistics.blockchain.logisticsSystem.model.CommonResponse;
import com.logistics.blockchain.logisticsSystem.model.bo.*;
import com.logistics.blockchain.logisticsSystem.service.LogisticsSystemService;
import com.logistics.blockchain.logisticsSystem.service.UserService;
import org.fisco.bcos.sdk.crypto.keypair.CryptoKeyPair;
import org.fisco.bcos.sdk.transaction.model.dto.CallResponse;
import org.fisco.bcos.sdk.transaction.model.dto.TransactionResponse;
import org.fisco.bcos.sdk.client.Client;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.math.BigInteger;
import java.util.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;


/**
 * 物流系统控制器
 * 提供订单管理、司机分配、货物追踪等物流相关接口
 */
@RestController
@RequestMapping("/logistics")
public class LogisticsSystemController {

    private static final Logger logger = LoggerFactory.getLogger(LogisticsSystemController.class);

    private final LogisticsSystemService logisticsSystemService;
    private final UserService userService;
    private final Client client;
    private final RedisTemplate<String, String> redisTemplate;

    // 构造函数注入
    public LogisticsSystemController(LogisticsSystemService logisticsSystemService,
                                     UserService userService,
                                     Client client,
                                     RedisTemplate<String, String> redisTemplate) {
        this.logisticsSystemService = logisticsSystemService;
        this.userService = userService;
        this.client = client;
        this.redisTemplate = redisTemplate;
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
     * 创建订单接口 - 使用 Token 认证
     * @param orderData 创建订单输入参数（包含订单详细信息）
     * @param request HTTP 请求，用于获取会话信息和私钥
     * @return 交易响应结果
     */
    @PostMapping("/createOrder")
    public CommonResponse createOrder(@RequestBody Map<String, Object> orderData,
                                      HttpServletRequest request) {
        try {
            if (orderData == null) {
                return CommonResponse.fail("MISSING_ORDER_DATA", new Exception("缺少订单数据"));
            }

            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 构建订单输入对象
            LogisticsSystemCreateOrderInputBO input = new LogisticsSystemCreateOrderInputBO();
            input.set_receiver((String) orderData.get("_receiver"));
            input.set_from((String) orderData.get("_from"));
            input.set_to((String) orderData.get("_to"));
            input.set_sName((String) orderData.get("_sName"));
            input.set_sPhone((String) orderData.get("_sPhone"));
            input.set_rName((String) orderData.get("_rName"));
            input.set_rPhone((String) orderData.get("_rPhone"));

            // 使用用户私钥创建订单
            TransactionResponse response = logisticsSystemService.createOrder(input, userPrivateKey);

            // 记录日志
            CryptoKeyPair keyPair = client.getCryptoSuite().createKeyPair(userPrivateKey);
            logger.info("使用用户私钥创建订单，发货人地址：{}", keyPair.getAddress());

            return CommonResponse.ok(response);

        } catch (Exception e) {
            logger.error("创建订单失败：{}", e.getMessage(), e);
            return CommonResponse.fail("CREATE_ORDER_FAILED", e);
        }
    }

    /**
     * 分配司机接口 - 使用 Token 认证
     * @param input 分配司机输入参数，包含订单 ID 和司机信息
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/assignDrivers")
    public CommonResponse assignDrivers(@RequestBody LogisticsSystemAssignDriversInputBO input,
                                        HttpServletRequest request) {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 预检查：查询订单状态，只有"已创建(Created)"状态的订单才能分配司机
            LogisticsSystemBasicOrdersInputBO basicInput = new LogisticsSystemBasicOrdersInputBO();
            basicInput.setArg0(input.getOrderId());
            CallResponse basicResponse = logisticsSystemService.basicOrders(basicInput);
            List<Object> basicValues = basicResponse.getReturnObject();
            if (basicValues != null && basicValues.size() >= 3) {
                BigInteger status = (BigInteger) basicValues.get(2);
                if (status.intValue() != 0) {
                    return CommonResponse.fail("ORDER_NOT_CREATED",
                            new Exception("只有已创建状态的订单才能分配司机，当前订单状态不允许分配"));
                }
            }

            // 使用用户私钥调用分配司机接口
            TransactionResponse response = logisticsSystemService.assignDrivers(input, userPrivateKey);

            System.out.println("用户分配司机成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("分配司机失败：" + e.getMessage());
            return CommonResponse.fail("ASSIGN_DRIVER_FAILED", e);
        }
    }

    /**
     * 确认收货接口 - 使用 Token 认证
     * @param input 确认收货输入参数，包含订单 ID 和接收状态
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/confirmReceipt")
    public CommonResponse confirmReceipt(@RequestBody LogisticsSystemConfirmReceiptInputBO input,
                                         HttpServletRequest request)  {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用确认收货接口
            TransactionResponse response = logisticsSystemService.confirmReceipt(input, userPrivateKey);

            System.out.println("用户确认收货成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("确认收货失败：" + e.getMessage());
            return CommonResponse.fail("CONFIRM_RECEIPT_FAILED", e);
        }
    }

    /**
     * 批量更新订单状态接口 - 使用 Token 认证
     * @param input 批量更新订单状态输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/batchUpdateOrderStatus")
    public CommonResponse batchUpdateOrderStatus(@RequestBody LogisticsSystemBatchUpdateOrderStatusInputBO input,
                                                 HttpServletRequest request)  {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用批量更新订单状态接口
            TransactionResponse response = logisticsSystemService.batchUpdateOrderStatus(input, userPrivateKey);

            System.out.println("用户批量更新订单状态成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("批量更新订单状态失败：" + e.getMessage());
            return CommonResponse.fail("BATCH_UPDATE_ORDER_STATUS_FAILED", e);
        }
    }

    /**
     * 设置用户合约接口 - 使用 Token 认证
     * @param input 设置用户合约输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/setUserContract")
    public CommonResponse setUserContract(@RequestBody LogisticsSystemSetUserContractInputBO input,
                                          HttpServletRequest request)  {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用设置用户合约接口
            TransactionResponse response = logisticsSystemService.setUserContract(input, userPrivateKey);

            System.out.println("用户设置用户合约成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("设置用户合约失败：" + e.getMessage());
            return CommonResponse.fail("SET_USER_CONTRACT_FAILED", e);
        }
    }

    /**
     * 司机取货接口 (阶段 1) - 使用 Token 认证
     * @param input 司机取货输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/pickupCargo1")
    public CommonResponse pickupCargo1(@RequestBody LogisticsSystemPickupCargo1InputBO input,
                                       HttpServletRequest request)  {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用司机取货接口
            TransactionResponse response = logisticsSystemService.pickupCargo1(input, userPrivateKey);

            System.out.println("司机取货成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("司机取货失败：" + e.getMessage());
            return CommonResponse.fail("PICKUP_CARGO_FAILED", e);
        }
    }

    /**
     * 司机取货接口 (阶段 2) - 使用 Token 认证
     * @param input 司机取货输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/pickupCargo2")
    public CommonResponse pickupCargo2(@RequestBody LogisticsSystemPickupCargo2InputBO input,
                                       HttpServletRequest request) {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用司机取货接口
            TransactionResponse response = logisticsSystemService.pickupCargo2(input, userPrivateKey);

            System.out.println("司机取货成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("司机取货失败：" + e.getMessage());
            return CommonResponse.fail("PICKUP_CARGO_FAILED", e);
        }
    }

    /**
     * 司机取货接口 (阶段 3) - 使用 Token 认证
     * @param input 司机取货输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/pickupCargo3")
    public CommonResponse pickupCargo3(@RequestBody LogisticsSystemPickupCargo3InputBO input,
                                       HttpServletRequest request)  {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用司机取货接口
            TransactionResponse response = logisticsSystemService.pickupCargo3(input, userPrivateKey);

            System.out.println("司机取货成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("司机取货失败：" + e.getMessage());
            return CommonResponse.fail("PICKUP_CARGO_FAILED", e);
        }
    }

    /**
     * 司机取货接口 (阶段 4) - 使用 Token 认证
     * @param input 司机取货输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/pickupCargo4")
    public CommonResponse pickupCargo4(@RequestBody LogisticsSystemPickupCargo4InputBO input,
                                       HttpServletRequest request)  {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用司机取货接口
            TransactionResponse response = logisticsSystemService.pickupCargo4(input, userPrivateKey);

            System.out.println("司机取货成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("司机取货失败：" + e.getMessage());
            return CommonResponse.fail("PICKUP_CARGO_FAILED", e);
        }
    }

    /**
     * 司机取货接口 (阶段 5) - 使用 Token 认证
     * @param input 司机取货输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/pickupCargo5")
    public CommonResponse pickupCargo5(@RequestBody LogisticsSystemPickupCargo5InputBO input,
                                       HttpServletRequest request)  {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用司机取货接口
            TransactionResponse response = logisticsSystemService.pickupCargo5(input, userPrivateKey);

            System.out.println("司机取货成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("司机取货失败：" + e.getMessage());
            return CommonResponse.fail("PICKUP_CARGO_FAILED", e);
        }
    }

    /**
     * 标记送达接口 (阶段 1) - 使用 Token 认证
     * @param input 标记送达输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/markDelivered1")
    public CommonResponse markDelivered1(@RequestBody LogisticsSystemMarkDelivered1InputBO input,
                                         HttpServletRequest request) {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用标记送达接口
            TransactionResponse response = logisticsSystemService.markDelivered1(input, userPrivateKey);

            System.out.println("标记送达成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("标记送达失败：" + e.getMessage());
            return CommonResponse.fail("MARK_DELIVERED_FAILED", e);
        }
    }

    /**
     * 标记送达接口 (阶段 2) - 使用 Token 认证
     * @param input 标记送达输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/markDelivered2")
    public CommonResponse markDelivered2(@RequestBody LogisticsSystemMarkDelivered2InputBO input,
                                         HttpServletRequest request) {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用标记送达接口
            TransactionResponse response = logisticsSystemService.markDelivered2(input, userPrivateKey);

            System.out.println("标记送达成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("标记送达失败：" + e.getMessage());
            return CommonResponse.fail("MARK_DELIVERED_FAILED", e);
        }
    }

    /**
     * 标记送达接口 (阶段 3) - 使用 Token 认证
     * @param input 标记送达输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/markDelivered3")
    public CommonResponse markDelivered3(@RequestBody LogisticsSystemMarkDelivered3InputBO input,
                                         HttpServletRequest request) {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用标记送达接口
            TransactionResponse response = logisticsSystemService.markDelivered3(input, userPrivateKey);

            System.out.println("标记送达成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("标记送达失败：" + e.getMessage());
            return CommonResponse.fail("MARK_DELIVERED_FAILED", e);
        }
    }

    /**
     * 标记送达接口 (阶段 4) - 使用 Token 认证
     * @param input 标记送达输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/markDelivered4")
    public CommonResponse markDelivered4(@RequestBody LogisticsSystemMarkDelivered4InputBO input,
                                         HttpServletRequest request) {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用标记送达接口
            TransactionResponse response = logisticsSystemService.markDelivered4(input, userPrivateKey);

            System.out.println("标记送达成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("标记送达失败：" + e.getMessage());
            return CommonResponse.fail("MARK_DELIVERED_FAILED", e);
        }
    }

    /**
     * 标记送达接口 (阶段 5) - 使用 Token 认证
     * @param input 标记送达输入参数
     * @param request HTTP 请求，用于获取会话信息
     * @return 交易响应结果
     */
    @PostMapping("/markDelivered5")
    public CommonResponse markDelivered5(@RequestBody LogisticsSystemMarkDelivered5InputBO input,
                                         HttpServletRequest request)  {
        try {
            // 从 Authorization Header 获取私钥
            String userPrivateKey = getPrivateKeyFromToken(request);

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥，请先登录"));
            }

            // 使用用户私钥调用标记送达接口
            TransactionResponse response = logisticsSystemService.markDelivered5(input, userPrivateKey);

            System.out.println("标记送达成功");
            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("标记送达失败：" + e.getMessage());
            return CommonResponse.fail("MARK_DELIVERED_FAILED", e);
        }
    }

    /**
     * 获取用户订单接口
     * @param userAddress 用户区块链地址
     * @return 查询响应结果，包含用户订单列表
     * @throws Exception 当查询用户订单过程中出现错误时抛出
     */
    @GetMapping("/userOrders")
    public CommonResponse getUserOrders(
            @RequestParam("userAddress") String userAddress) throws Exception {

        LogisticsSystemGetUserOrdersInputBO input = new LogisticsSystemGetUserOrdersInputBO();
        input.setUser(userAddress);

        CallResponse response = logisticsSystemService.getUserOrders(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取司机信息接口
     * @param orderId 订单 ID
     * @param segment 运输段号
     * @return 查询响应结果，包含司机信息
     * @throws Exception 当查询司机信息过程中出现错误时抛出
     */
    @GetMapping("/driver")
    public CommonResponse getDriver(
            @RequestParam("orderId") BigInteger orderId,
            @RequestParam("segment") BigInteger segment) throws Exception {

        LogisticsSystemGetDriverInputBO input = new LogisticsSystemGetDriverInputBO();
        input.setOrderId(orderId);
        input.setSeg(segment);  // 使用正确的字段名 seg 而不是 segment

        CallResponse response = logisticsSystemService.getDriver(input);
        return CommonResponse.ok(response);
    }


    /**
     * 获取配送信息接口
     * @param orderId 订单 ID
     * @param segment 运输段号
     * @return 查询响应结果，包含配送信息
     * @throws Exception 当查询配送信息过程中出现错误时抛出
     */
    @GetMapping("/deliveries")
    public CommonResponse getDeliveries(
            @RequestParam("orderId") BigInteger orderId,
            @RequestParam("segment") BigInteger segment) throws Exception {

        // 构建输入对象
        LogisticsSystemDeliveriesInputBO input = new LogisticsSystemDeliveriesInputBO();
        input.setArg0(orderId);
        input.setArg1(segment);

        CallResponse response = logisticsSystemService.getDeliveries(input);

        // 直接返回原始数据，不进行任何处理
        return CommonResponse.ok(response);
    }




    /**
     * 获取配送是否存在接口
     * @param orderId 订单 ID
     * @param segment 运输段号
     * @return 查询响应结果，包含配送存在状态
     * @throws Exception 当查询配送是否存在过程中出现错误时抛出
     */
    @GetMapping("/deliveryExists")
    public CommonResponse getDeliveryExists(
            @RequestParam("orderId") BigInteger orderId,
            @RequestParam("segment") BigInteger segment) throws Exception {

        LogisticsSystemGetDeliveryExistsInputBO input = new LogisticsSystemGetDeliveryExistsInputBO();
        input.setOid(orderId);  // 使用正确的字段名 oid
        input.setSeg(segment);  // 使用正确的字段名 seg

        CallResponse response = logisticsSystemService.getDeliveryExists(input);
        return CommonResponse.ok(response);
    }




    /**
     * 获取配送重量接口
     * @param orderId 订单 ID
     * @param segment 运输段号
     * @return 查询响应结果，包含配送重量信息
     * @throws Exception 当查询配送重量过程中出现错误时抛出
     */
    @GetMapping("/deliveryWeight")
    public CommonResponse getDeliveryWeight(
            @RequestParam("orderId") BigInteger orderId,
            @RequestParam("segment") BigInteger segment) throws Exception {

        LogisticsSystemGetDeliveryWeightInputBO input = new LogisticsSystemGetDeliveryWeightInputBO();
        input.setOid(orderId);
        input.setSeg(segment);

        CallResponse response = logisticsSystemService.getDeliveryWeight(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取配送时间接口
     * @param orderId 订单 ID
     * @param segment 运输段号
     * @return 查询响应结果，包含配送时间信息
     * @throws Exception 当查询配送时间过程中出现错误时抛出
     */
    @GetMapping("/deliveryTime")
    public CommonResponse getDeliveryTime(
            @RequestParam("orderId") BigInteger orderId,
            @RequestParam("segment") BigInteger segment) throws Exception {

        LogisticsSystemGetDeliveryTimeInputBO input = new LogisticsSystemGetDeliveryTimeInputBO();
        input.setOid(orderId);
        input.setSeg(segment);

        CallResponse response = logisticsSystemService.getDeliveryTime(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取配送照片哈希接口
     * @param orderId 订单 ID
     * @param segment 运输段号
     * @return 查询响应结果，包含配送照片哈希信息
     * @throws Exception 当查询配送照片哈希过程中出现错误时抛出
     */
    @GetMapping("/deliveryPhotoHash")
    public CommonResponse getDeliveryPhotoHash(
            @RequestParam("orderId") BigInteger orderId,
            @RequestParam("segment") BigInteger segment) throws Exception {

        LogisticsSystemGetDeliveryPhotoHashInputBO input = new LogisticsSystemGetDeliveryPhotoHashInputBO();
        input.setOid(orderId);
        input.setSeg(segment);

        CallResponse response = logisticsSystemService.getDeliveryPhotoHash(input);
        return CommonResponse.ok(response);
    }


    /**
     * 获取订单状态历史接口
     * @param orderId 订单 ID
     * @return 查询响应结果，包含订单状态历史信息
     * @throws Exception 当查询订单状态历史过程中出现错误时抛出
     */
    @GetMapping("/orderStatusHistory")
    public CommonResponse getOrderStatusHistory(
            @RequestParam("orderId") BigInteger orderId) throws Exception {

        LogisticsSystemGetOrderStatusHistoryInputBO input = new LogisticsSystemGetOrderStatusHistoryInputBO();
        input.setOrderId(orderId);  // 使用正确的字段名 orderId

        CallResponse response = logisticsSystemService.getOrderStatusHistory(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取基础订单信息接口
     * @param orderId 订单 ID
     * @return 查询响应结果，包含基础订单信息
     * @throws Exception 当查询基础订单信息过程中出现错误时抛出
     */
    @GetMapping("/basicOrders")
    public CommonResponse getBasicOrders(
            @RequestParam("orderId") BigInteger orderId) throws Exception {

        LogisticsSystemBasicOrdersInputBO input = new LogisticsSystemBasicOrdersInputBO();
        input.setArg0(orderId);  // 使用正确的字段名 arg0

        CallResponse response = logisticsSystemService.basicOrders(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取字符串信息接口
     * @param orderId 订单 ID
     * @return 查询响应结果，包含字符串信息
     * @throws Exception 当查询字符串信息过程中出现错误时抛出
     */
    @GetMapping("/stringInfos")
    public CommonResponse getStringInfos(
            @RequestParam("orderId") BigInteger orderId) throws Exception {

        LogisticsSystemStringInfosInputBO input = new LogisticsSystemStringInfosInputBO();
        input.setArg0(orderId);  // 使用正确的字段名 arg0

        CallResponse response = logisticsSystemService.stringInfos(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取司机信息列表接口
     * @param orderId 订单 ID
     * @return 查询响应结果，包含司机信息列表
     * @throws Exception 当查询司机信息列表过程中出现错误时抛出
     */
    @GetMapping("/driverInfos")
    public CommonResponse getDriverInfos(
            @RequestParam("orderId") BigInteger orderId) throws Exception {

        LogisticsSystemDriverInfosInputBO input = new LogisticsSystemDriverInfosInputBO();
        input.setArg0(orderId);  // 使用正确的字段名 arg0

        CallResponse response = logisticsSystemService.driverInfos(input);
        return CommonResponse.ok(response);
    }


    /**
     * 获取订单数量接口
     * @return 查询响应结果，包含订单数量信息
     * @throws Exception 当查询订单数量过程中出现错误时抛出
     */
    @GetMapping("/orderCount")
    public CommonResponse getOrderCount() throws Exception {
        CallResponse response = logisticsSystemService.getOrderCount();
        return CommonResponse.ok(response);
    }

    /**
     * 获取公司信息接口
     * @return 查询响应结果，包含公司信息
     * @throws Exception 当查询公司信息过程中出现错误时抛出
     */
    @GetMapping("/company")
    public CommonResponse getCompany() throws Exception {
        CallResponse response = logisticsSystemService.company();
        return CommonResponse.ok(response);
    }

    /**
     * 获取时间预言机接口
     * @return 查询响应结果，包含时间预言机信息
     * @throws Exception 当查询时间预言机过程中出现错误时抛出
     */
    @GetMapping("/timeOracle")
    public CommonResponse getTimeOracle() throws Exception {
        CallResponse response = logisticsSystemService.timeOracle();
        return CommonResponse.ok(response);
    }

    /**
     * 获取用户合约接口
     * @return 查询响应结果，包含用户合约信息
     * @throws Exception 当查询用户合约过程中出现错误时抛出
     */
    @GetMapping("/userContract")
    public CommonResponse getUserContract() throws Exception {
        CallResponse response = logisticsSystemService.userContract();
        return CommonResponse.ok(response);
    }

    /**
     * 获取用户的所有订单接口（按用户地址查询）
     * @param userAddress 用户区块链地址
     * @return 查询响应结果，包含用户的所有订单 ID 列表
     */
    @GetMapping("/user/{userAddress}/orders")
    public CommonResponse getUserOrdersByAddress(@PathVariable String userAddress) {
        try {
            LogisticsSystemGetUserOrdersInputBO input = new LogisticsSystemGetUserOrdersInputBO();
            input.setUser(userAddress);
            CallResponse response = logisticsSystemService.getUserOrders(input);

            // 提取订单 ID 列表处理逻辑
            List<BigInteger> orderIds = extractOrderIdsFromResponse(response);

            Map<String, Object> result = new HashMap<>();
            result.put("userAddress", userAddress);
            result.put("orderCount", orderIds.size());
            result.put("orderIds", orderIds);
            result.put("rawData", response != null ? response.getReturnObject() : null);
            result.put("message", "查询成功");

            return CommonResponse.ok(result);

        } catch (Exception e) {
            Map<String, Object> error = new HashMap<>();
            error.put("userAddress", userAddress);
            error.put("error", e.getMessage());
            error.put("message", "查询失败");
            return CommonResponse.ok(error);
        }
    }

    /**
     * 从响应中提取订单 ID 列表
     * @param response 调用链返回的响应对象
     * @return 订单 ID 列表
     */
    private List<BigInteger> extractOrderIdsFromResponse(CallResponse response) {
        List<BigInteger> orderIds = new ArrayList<>();

        if (response != null && response.getReturnObject() != null) {
            // 处理不同的返回格式
            for (Object obj : response.getReturnObject()) {
                if (obj instanceof BigInteger) {
                    orderIds.add((BigInteger) obj);
                } else if (obj instanceof String) {
                    // 处理字符串格式 "[ 1 ]"
                    String str = (String) obj;
                    // 移除方括号和空格
                    str = str.replaceAll("[\\[\\]\\s]", "");
                    if (!str.isEmpty()) {
                        try {
                            orderIds.add(new BigInteger(str));
                        } catch (NumberFormatException e) {
                            // 忽略无效数字
                            logger.warn("解析订单 ID 时遇到无效数字格式：{}", str);
                        }
                    }
                }
            }
        }

        return orderIds;
    }


    /**
     * 获取指定订单的详细信息
     * @param orderId 订单 ID
     * @return 查询响应结果，包含订单详细信息
     * @throws Exception 当查询过程中出现错误时抛出
     */
    @GetMapping("/order/{orderId}")
    public CommonResponse getOrderDetail(@PathVariable BigInteger orderId) throws Exception {
        // 创建 Map 来存储组合的订单详情
        Map<String, Object> orderDetail = new HashMap<>();

        // 获取基础订单信息
        LogisticsSystemBasicOrdersInputBO basicInput = new LogisticsSystemBasicOrdersInputBO();
        basicInput.setArg0(orderId);  // 修正：使用 arg0 而不是 orderId
        CallResponse basicResponse = logisticsSystemService.basicOrders(basicInput);
        orderDetail.put("basicInfo", basicResponse);

        // 获取字符串信息
        LogisticsSystemStringInfosInputBO stringInput = new LogisticsSystemStringInfosInputBO();
        stringInput.setArg0(orderId);  // 修正：使用 arg0 而不是 orderId
        CallResponse stringResponse = logisticsSystemService.stringInfos(stringInput);
        orderDetail.put("stringInfo", stringResponse);

        return CommonResponse.ok(orderDetail);
    }

    /**
     * 单文件上传接口
     * @param file 上传的文件
     * @param orderId 关联的订单 ID（可选）
     * @return 上传结果，包含文件信息和哈希值
     */
    @PostMapping("/upload/image")
    public CommonResponse uploadImage(@RequestParam("file") MultipartFile file,
                                      @RequestParam(value = "orderId", required = false) BigInteger orderId,
                                      @RequestParam(value = "photoHash", required = false) String photoHash) {
        try {
            if (file.isEmpty()) {
                return CommonResponse.fail("EMPTY_FILE", new Exception("上传文件不能为空"));
            }

            // 验证文件类型
            String contentType = file.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                return CommonResponse.fail("INVALID_FILE_TYPE", new Exception("只支持图片文件上传"));
            }

            // 使用前端传来的原始文件名，添加空值检查
            String originalFilename = file.getOriginalFilename();
            if (originalFilename == null || originalFilename.isEmpty()) {
                return CommonResponse.fail("MISSING_FILENAME", new Exception("文件名不能为空"));
            }
            originalFilename = StringUtils.cleanPath(originalFilename);

            // 设置上传路径
            String uploadDir = "uploads/images/";
            Path uploadPath = Paths.get(uploadDir);

            // 创建目录如果不存在
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }

            // 保存文件（使用原始文件名）
            Path filePath = uploadPath.resolve(originalFilename);
            Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

            // 计算文件哈希值
            String fileHash = calculateFileHash(filePath.toFile());

            // 如果提供了 photoHash，额外保存一份以 photoHash 命名的副本，方便后续通过链上哈希检索图片
            if (photoHash != null && !photoHash.isEmpty()) {
                String photoHashFilename = photoHash + ".jpg";
                Path photoHashPath = uploadPath.resolve(photoHashFilename);
                Files.copy(filePath, photoHashPath, StandardCopyOption.REPLACE_EXISTING);
            }

            // 准备返回数据
            Map<String, Object> result = new HashMap<>();
            result.put("fileName", originalFilename);
            result.put("originalName", originalFilename);
            result.put("fileSize", file.getSize());
            result.put("fileType", contentType);
            result.put("filePath", filePath.toString());
            result.put("fileHash", fileHash);
            result.put("uploadTime", System.currentTimeMillis());

            if (orderId != null) {
                result.put("orderId", orderId);
            }

            if (photoHash != null && !photoHash.isEmpty()) {
                String photoHashFilename = photoHash + ".jpg";
                result.put("photoHashFilename", photoHashFilename);
            }

            logger.info("图片文件上传成功：{}, 哈希值：{}", originalFilename, fileHash);

            return CommonResponse.ok(result);

        } catch (IOException e) {
            logger.error("文件上传失败：{}", e.getMessage(), e);
            return CommonResponse.fail("UPLOAD_FAILED", e);
        } catch (Exception e) {
            logger.error("文件处理异常：{}", e.getMessage(), e);
            return CommonResponse.fail("PROCESS_ERROR", e);
        }
    }


    /**
     * 计算文件 SHA-256 哈希值
     * @param file 文件对象
     * @return 文件哈希值
     * @throws IOException IO 异常
     * @throws NoSuchAlgorithmException 算法异常
     */
    private String calculateFileHash(File file) throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] fileBytes = Files.readAllBytes(file.toPath());
        byte[] hashBytes = digest.digest(fileBytes);

        StringBuilder hexString = new StringBuilder();
        for (byte b : hashBytes) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }
        return hexString.toString();
    }


}
