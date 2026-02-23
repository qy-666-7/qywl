package com.logistics.blockchain.logisticsSystem.controller;

import com.logistics.blockchain.logisticsSystem.model.CommonResponse;
import com.logistics.blockchain.logisticsSystem.model.bo.*;
import com.logistics.blockchain.logisticsSystem.service.LogisticsSystemService;
import com.logistics.blockchain.logisticsSystem.service.UserService;
import org.fisco.bcos.sdk.crypto.keypair.CryptoKeyPair;
import org.fisco.bcos.sdk.transaction.model.dto.CallResponse;
import org.fisco.bcos.sdk.transaction.model.dto.TransactionResponse;
import org.fisco.bcos.sdk.client.Client;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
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

    @Autowired
    private LogisticsSystemService logisticsSystemService;
    @Autowired
    private UserService userService; // 添加UserService注入

    @Autowired
    private Client client; // 添加Client注入

    /**
     * 创建订单接口 - 支持用户私钥
     * @param requestData 创建订单输入参数
     * @param request HTTP请求，用于获取会话信息
     * @return 交易响应结果
     * @throws Exception 当创建订单过程中出现错误时抛出
     */
    @PostMapping("/createOrder")
    public CommonResponse createOrder(@RequestBody Map<String, Object> requestData, HttpServletRequest request) throws Exception {
        try {
            // 从请求数据中提取订单信息和私钥
            @SuppressWarnings("unchecked")
            Map<String, Object> orderData = (Map<String, Object>) requestData.get("orderData");
            String userPrivateKey = (String) requestData.get("privateKey");

            if (orderData == null) {
                return CommonResponse.fail("MISSING_ORDER_DATA", new Exception("缺少订单数据"));
            }

            if (userPrivateKey == null || userPrivateKey.isEmpty()) {
                return CommonResponse.fail("NO_PRIVATE_KEY", new Exception("未找到用户私钥"));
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
            System.out.println("使用用户私钥创建订单，发货人地址: " + keyPair.getAddress());

            return CommonResponse.ok(response);

        } catch (Exception e) {
            System.err.println("创建订单失败: " + e.getMessage());
            e.printStackTrace();
            return CommonResponse.fail("CREATE_ORDER_FAILED", e);
        }
    }

    /**
     * 分配司机接口
     * @param input 分配司机输入参数，包含订单ID和司机信息
     * @return 交易响应结果
     * @throws Exception 当分配司机过程中出现错误时抛出
     */
    @PostMapping("/assignDrivers")
    public CommonResponse assignDrivers(@RequestBody LogisticsSystemAssignDriversInputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.assignDrivers(input);
        return CommonResponse.ok(response);
    }

    /**
     * 确认收货接口
     * @param input 确认收货输入参数，包含订单ID和接收状态
     * @return 交易响应结果
     * @throws Exception 当确认收货过程中出现错误时抛出
     */
    @PostMapping("/confirmReceipt")
    public CommonResponse confirmReceipt(@RequestBody LogisticsSystemConfirmReceiptInputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.confirmReceipt(input);
        return CommonResponse.ok(response);
    }

    /**
     * 批量创建订单接口
     * @param input 批量创建订单输入参数
     * @return 交易响应结果
     * @throws Exception 当批量创建订单过程中出现错误时抛出
     */
    @PostMapping("/batchCreateOrders")
    public CommonResponse batchCreateOrders(@RequestBody LogisticsSystemBatchCreateOrdersInputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.batchCreateOrders(input);
        return CommonResponse.ok(response);
    }

    /**
     * 批量分配司机接口
     * @param input 批量分配司机输入参数
     * @return 交易响应结果
     * @throws Exception 当批量分配司机过程中出现错误时抛出
     */
    @PostMapping("/batchAssignDrivers")
    public CommonResponse batchAssignDrivers(@RequestBody LogisticsSystemBatchAssignDriversInputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.batchAssignDrivers(input);
        return CommonResponse.ok(response);
    }

    /**
     * 批量更新订单状态接口
     * @param input 批量更新订单状态输入参数
     * @return 交易响应结果
     * @throws Exception 当批量更新订单状态过程中出现错误时抛出
     */
    @PostMapping("/batchUpdateOrderStatus")
    public CommonResponse batchUpdateOrderStatus(@RequestBody LogisticsSystemBatchUpdateOrderStatusInputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.batchUpdateOrderStatus(input);
        return CommonResponse.ok(response);
    }

    /**
     * 设置用户合约接口
     * @param input 设置用户合约输入参数
     * @return 交易响应结果
     * @throws Exception 当设置用户合约过程中出现错误时抛出
     */
    @PostMapping("/setUserContract")
    public CommonResponse setUserContract(@RequestBody LogisticsSystemSetUserContractInputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.setUserContract(input);
        return CommonResponse.ok(response);
    }

    /**
     * 司机取货接口(阶段1)
     * @param input 司机取货输入参数
     * @return 交易响应结果
     * @throws Exception 当司机取货过程中出现错误时抛出
     */
    @PostMapping("/pickupCargo1")
    public CommonResponse pickupCargo1(@RequestBody LogisticsSystemPickupCargo1InputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.pickupCargo1(input);
        return CommonResponse.ok(response);
    }

    /**
     * 司机取货接口(阶段2)
     * @param input 司机取货输入参数
     * @return 交易响应结果
     * @throws Exception 当司机取货过程中出现错误时抛出
     */
    @PostMapping("/pickupCargo2")
    public CommonResponse pickupCargo2(@RequestBody LogisticsSystemPickupCargo2InputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.pickupCargo2(input);
        return CommonResponse.ok(response);
    }

    /**
     * 司机取货接口(阶段3)
     * @param input 司机取货输入参数
     * @return 交易响应结果
     * @throws Exception 当司机取货过程中出现错误时抛出
     */
    @PostMapping("/pickupCargo3")
    public CommonResponse pickupCargo3(@RequestBody LogisticsSystemPickupCargo3InputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.pickupCargo3(input);
        return CommonResponse.ok(response);
    }

    /**
     * 司机取货接口(阶段4)
     * @param input 司机取货输入参数
     * @return 交易响应结果
     * @throws Exception 当司机取货过程中出现错误时抛出
     */
    @PostMapping("/pickupCargo4")
    public CommonResponse pickupCargo4(@RequestBody LogisticsSystemPickupCargo4InputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.pickupCargo4(input);
        return CommonResponse.ok(response);
    }

    /**
     * 司机取货接口(阶段5)
     * @param input 司机取货输入参数
     * @return 交易响应结果
     * @throws Exception 当司机取货过程中出现错误时抛出
     */
    @PostMapping("/pickupCargo5")
    public CommonResponse pickupCargo5(@RequestBody LogisticsSystemPickupCargo5InputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.pickupCargo5(input);
        return CommonResponse.ok(response);
    }

    /**
     * 标记送达接口(阶段1)
     * @param input 标记送达输入参数
     * @return 交易响应结果
     * @throws Exception 当标记送达过程中出现错误时抛出
     */
    @PostMapping("/markDelivered1")
    public CommonResponse markDelivered1(@RequestBody LogisticsSystemMarkDelivered1InputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.markDelivered1(input);
        return CommonResponse.ok(response);
    }

    /**
     * 标记送达接口(阶段2)
     * @param input 标记送达输入参数
     * @return 交易响应结果
     * @throws Exception 当标记送达过程中出现错误时抛出
     */
    @PostMapping("/markDelivered2")
    public CommonResponse markDelivered2(@RequestBody LogisticsSystemMarkDelivered2InputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.markDelivered2(input);
        return CommonResponse.ok(response);
    }

    /**
     * 标记送达接口(阶段3)
     * @param input 标记送达输入参数
     * @return 交易响应结果
     * @throws Exception 当标记送达过程中出现错误时抛出
     */
    @PostMapping("/markDelivered3")
    public CommonResponse markDelivered3(@RequestBody LogisticsSystemMarkDelivered3InputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.markDelivered3(input);
        return CommonResponse.ok(response);
    }

    /**
     * 标记送达接口(阶段4)
     * @param input 标记送达输入参数
     * @return 交易响应结果
     * @throws Exception 当标记送达过程中出现错误时抛出
     */
    @PostMapping("/markDelivered4")
    public CommonResponse markDelivered4(@RequestBody LogisticsSystemMarkDelivered4InputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.markDelivered4(input);
        return CommonResponse.ok(response);
    }

    /**
     * 标记送达接口(阶段5)
     * @param input 标记送达输入参数
     * @return 交易响应结果
     * @throws Exception 当标记送达过程中出现错误时抛出
     */
    @PostMapping("/markDelivered5")
    public CommonResponse markDelivered5(@RequestBody LogisticsSystemMarkDelivered5InputBO input) throws Exception {
        TransactionResponse response = logisticsSystemService.markDelivered5(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取用户订单接口
     * @param input 获取用户订单输入参数，包含用户地址
     * @return 查询响应结果，包含用户订单列表
     * @throws Exception 当查询用户订单过程中出现错误时抛出
     */
    @GetMapping("/userOrders")
    public CommonResponse getUserOrders(LogisticsSystemGetUserOrdersInputBO input) throws Exception {
        CallResponse response = logisticsSystemService.getUserOrders(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取司机信息接口
     * @param input 获取司机信息输入参数，包含订单ID和阶段
     * @return 查询响应结果，包含司机信息
     * @throws Exception 当查询司机信息过程中出现错误时抛出
     */
    @GetMapping("/driver")
    public CommonResponse getDriver(LogisticsSystemGetDriverInputBO input) throws Exception {
        CallResponse response = logisticsSystemService.getDriver(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取配送信息接口
     * @param input 获取配送信息输入参数
     * @return 查询响应结果，包含配送信息
     * @throws Exception 当查询配送信息过程中出现错误时抛出
     */
    @GetMapping("/deliveries")
    public CommonResponse getDeliveries(LogisticsSystemDeliveriesInputBO input) throws Exception {
        CallResponse response = logisticsSystemService.getDeliveries(input); // 调用修正后的方法名
        return CommonResponse.ok(response);
    }


    /**
     * 获取配送是否存在接口
     * @param input 获取配送是否存在输入参数
     * @return 查询响应结果，包含配送存在状态
     * @throws Exception 当查询配送是否存在过程中出现错误时抛出
     */
    @GetMapping("/deliveryExists")
    public CommonResponse getDeliveryExists(LogisticsSystemGetDeliveryExistsInputBO input) throws Exception {
        CallResponse response = logisticsSystemService.getDeliveryExists(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取配送重量接口
     * @param input 获取配送重量输入参数
     * @return 查询响应结果，包含配送重量信息
     * @throws Exception 当查询配送重量过程中出现错误时抛出
     */
    @GetMapping("/deliveryWeight")
    public CommonResponse getDeliveryWeight(LogisticsSystemGetDeliveryWeightInputBO input) throws Exception {
        CallResponse response = logisticsSystemService.getDeliveryWeight(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取配送时间接口
     * @param input 获取配送时间输入参数
     * @return 查询响应结果，包含配送时间信息
     * @throws Exception 当查询配送时间过程中出现错误时抛出
     */
    @GetMapping("/deliveryTime")
    public CommonResponse getDeliveryTime(LogisticsSystemGetDeliveryTimeInputBO input) throws Exception {
        CallResponse response = logisticsSystemService.getDeliveryTime(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取配送照片哈希接口
     * @param input 获取配送照片哈希输入参数
     * @return 查询响应结果，包含配送照片哈希信息
     * @throws Exception 当查询配送照片哈希过程中出现错误时抛出
     */
    @GetMapping("/deliveryPhotoHash")
    public CommonResponse getDeliveryPhotoHash(LogisticsSystemGetDeliveryPhotoHashInputBO input) throws Exception {
        CallResponse response = logisticsSystemService.getDeliveryPhotoHash(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取订单状态历史接口
     * @param input 获取订单状态历史输入参数
     * @return 查询响应结果，包含订单状态历史信息
     * @throws Exception 当查询订单状态历史过程中出现错误时抛出
     */
    @GetMapping("/orderStatusHistory")
    public CommonResponse getOrderStatusHistory(LogisticsSystemGetOrderStatusHistoryInputBO input) throws Exception {
        CallResponse response = logisticsSystemService.getOrderStatusHistory(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取基础订单信息接口
     * @param input 获取基础订单信息输入参数
     * @return 查询响应结果，包含基础订单信息
     * @throws Exception 当查询基础订单信息过程中出现错误时抛出
     */
    @GetMapping("/basicOrders")
    public CommonResponse getBasicOrders(LogisticsSystemBasicOrdersInputBO input) throws Exception {
        CallResponse response = logisticsSystemService.basicOrders(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取字符串信息接口
     * @param input 获取字符串信息输入参数
     * @return 查询响应结果，包含字符串信息
     * @throws Exception 当查询字符串信息过程中出现错误时抛出
     */
    @GetMapping("/stringInfos")
    public CommonResponse getStringInfos(LogisticsSystemStringInfosInputBO input) throws Exception {
        CallResponse response = logisticsSystemService.stringInfos(input);
        return CommonResponse.ok(response);
    }

    /**
     * 获取司机信息列表接口
     * @param input 获取司机信息列表输入参数
     * @return 查询响应结果，包含司机信息列表
     * @throws Exception 当查询司机信息列表过程中出现错误时抛出
     */
    @GetMapping("/driverInfos")
    public CommonResponse getDriverInfos(LogisticsSystemDriverInfosInputBO input) throws Exception {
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
     * @return 查询响应结果，包含用户的所有订单ID列表
     * @throws Exception 当查询过程中出现错误时抛出
     */
    @GetMapping("/user/{userAddress}/orders")
    public CommonResponse getUserOrdersByAddress(@PathVariable String userAddress) throws Exception {
        try {
            LogisticsSystemGetUserOrdersInputBO input = new LogisticsSystemGetUserOrdersInputBO();
            input.setUser(userAddress);
            CallResponse response = logisticsSystemService.getUserOrders(input);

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
                            }
                        }
                    }
                }
            }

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
     * 获取指定订单的详细信息
     * @param orderId 订单ID
     * @return 查询响应结果，包含订单详细信息
     * @throws Exception 当查询过程中出现错误时抛出
     */
    @GetMapping("/order/{orderId}")
    public CommonResponse getOrderDetail(@PathVariable BigInteger orderId) throws Exception {
        // 创建Map来存储组合的订单详情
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
     * @param orderId 关联的订单ID（可选）
     * @return 上传结果，包含文件信息和哈希值
     */
    @PostMapping("/upload/image")
    public CommonResponse uploadImage(@RequestParam("file") MultipartFile file,
                                      @RequestParam(value = "orderId", required = false) BigInteger orderId) {
        try {
            if (file.isEmpty()) {
                return CommonResponse.fail("EMPTY_FILE", new Exception("上传文件不能为空"));
            }

            // 验证文件类型
            String contentType = file.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                return CommonResponse.fail("INVALID_FILE_TYPE", new Exception("只支持图片文件上传"));
            }

            // 使用前端传来的原始文件名
            String originalFilename = StringUtils.cleanPath(file.getOriginalFilename());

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

            System.out.println("图片文件上传成功: " + originalFilename + ", 哈希值: " + fileHash);

            return CommonResponse.ok(result);

        } catch (IOException e) {
            System.err.println("文件上传失败: " + e.getMessage());
            return CommonResponse.fail("UPLOAD_FAILED", e);
        } catch (Exception e) {
            System.err.println("文件处理异常: " + e.getMessage());
            return CommonResponse.fail("PROCESS_ERROR", e);
        }
    }

    /**
     * 计算文件SHA-256哈希值
     * @param file 文件对象
     * @return 文件哈希值
     * @throws IOException IO异常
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
    // ... existing code ...

    /**
     * 获取司机参与的所有订单接口（精简版）
     * @param driverAddress 司机区块链地址
     * @return 查询响应结果，包含司机参与的所有订单信息
     * @throws Exception 当查询过程中出现错误时抛出
     */
    @GetMapping("/driver/{driverAddress}/orders")
    public CommonResponse getDriverOrders(@PathVariable String driverAddress) throws Exception {
        try {
            // 获取所有订单ID
            CallResponse orderCountResponse = logisticsSystemService.getOrderCount();
            BigInteger totalOrders = BigInteger.ZERO;

            if (orderCountResponse != null && orderCountResponse.getReturnObject() != null) {
                Object countObj = orderCountResponse.getReturnObject().get(0);
                if (countObj instanceof BigInteger) {
                    totalOrders = (BigInteger) countObj;
                } else if (countObj instanceof String) {
                    totalOrders = new BigInteger((String) countObj);
                }
            }

            List<Map<String, Object>> driverOrders = new ArrayList<>();

            // 遍历所有订单，检查司机是否参与
            for (BigInteger orderId = BigInteger.ONE;
                 orderId.compareTo(totalOrders) <= 0;
                 orderId = orderId.add(BigInteger.ONE)) {

                try {
                    // 获取订单的司机信息
                    LogisticsSystemDriverInfosInputBO driverInput = new LogisticsSystemDriverInfosInputBO();
                    driverInput.setArg0(orderId);
                    CallResponse driverInfoResponse = logisticsSystemService.driverInfos(driverInput);

                    if (driverInfoResponse != null && driverInfoResponse.getReturnObject() != null) {
                        List<Object> driverList = (List<Object>) driverInfoResponse.getReturnObject();

                        // 检查当前司机是否在该订单的司机列表中
                        boolean isDriverInOrder = false;
                        int driverSegment = 0;

                        for (int i = 0; i < driverList.size() && i < 5; i++) {
                            if (driverList.get(i) != null &&
                                    driverList.get(i).toString().equalsIgnoreCase(driverAddress)) {
                                isDriverInOrder = true;
                                driverSegment = i + 1; // 段号从1开始
                                break;
                            }
                        }

                        if (isDriverInOrder) {
                            // 获取精简的订单详细信息
                            Map<String, Object> orderDetail = getSimpleOrderDetailForDriver(orderId, driverSegment);
                            orderDetail.put("orderId", orderId);
                            orderDetail.put("driverSegment", driverSegment);
                            driverOrders.add(orderDetail);
                        }
                    }
                } catch (Exception e) {
                    System.err.println("处理订单 " + orderId + " 时出错: " + e.getMessage());
                    // 继续处理其他订单
                }
            }

            Map<String, Object> result = new HashMap<>();
            result.put("driverAddress", driverAddress);
            result.put("orderCount", driverOrders.size());
            result.put("orders", driverOrders);
            result.put("message", "查询成功");

            return CommonResponse.ok(result);

        } catch (Exception e) {
            Map<String, Object> error = new HashMap<>();
            error.put("driverAddress", driverAddress);
            error.put("error", e.getMessage());
            error.put("message", "查询失败");
            return CommonResponse.ok(error);
        }
    }

    /**
     * 为司机获取精简的订单详细信息
     */
    private Map<String, Object> getSimpleOrderDetailForDriver(BigInteger orderId, int segment) throws Exception {
        Map<String, Object> orderDetail = new HashMap<>();

        // 获取基础订单信息（精简版）
        LogisticsSystemBasicOrdersInputBO basicInput = new LogisticsSystemBasicOrdersInputBO();
        basicInput.setArg0(orderId);
        CallResponse basicResponse = logisticsSystemService.basicOrders(basicInput);

        if (basicResponse != null && basicResponse.getReturnObject() != null) {
            List<Object> basicData = basicResponse.getReturnObject();
            Map<String, Object> basicInfo = new HashMap<>();
            basicInfo.put("shipper", basicData.get(0));      // 发货人地址
            basicInfo.put("receiver", basicData.get(1));     // 收货人地址
            basicInfo.put("status", basicData.get(2));       // 订单状态
            basicInfo.put("driverCount", basicData.get(3));  // 司机数量
            orderDetail.put("basicInfo", basicInfo);
        }

        // 获取字符串信息（精简版）
        LogisticsSystemStringInfosInputBO stringInput = new LogisticsSystemStringInfosInputBO();
        stringInput.setArg0(orderId);
        CallResponse stringResponse = logisticsSystemService.stringInfos(stringInput);

        if (stringResponse != null && stringResponse.getReturnObject() != null) {
            List<Object> stringData = stringResponse.getReturnObject();
            Map<String, Object> stringInfo = new HashMap<>();
            stringInfo.put("fromLocation", stringData.get(0));    // 发货地址
            stringInfo.put("toLocation", stringData.get(1));      // 收货地址
            stringInfo.put("shipperName", stringData.get(2));     // 发货人姓名
            stringInfo.put("shipperPhone", stringData.get(3));    // 发货人电话
            stringInfo.put("receiverName", stringData.get(4));    // 收货人姓名
            stringInfo.put("receiverPhone", stringData.get(5));   // 收货人电话
            orderDetail.put("stringInfo", stringInfo);
        }

        // 获取当前段的交付信息（精简版）
        try {
            LogisticsSystemDeliveriesInputBO deliveryInput = new LogisticsSystemDeliveriesInputBO();
            deliveryInput.setArg0(orderId);
            deliveryInput.setArg1(BigInteger.valueOf(segment));
            CallResponse deliveryResponse = logisticsSystemService.getDeliveries(deliveryInput);

            if (deliveryResponse != null && deliveryResponse.getReturnObject() != null) {
                List<Object> deliveryData = deliveryResponse.getReturnObject();
                Map<String, Object> deliveryInfo = new HashMap<>();
                deliveryInfo.put("photoHash", deliveryData.get(0));   // 照片哈希
                deliveryInfo.put("weight", deliveryData.get(1));      // 重量
                deliveryInfo.put("timestamp", deliveryData.get(2));   // 时间戳
                orderDetail.put("deliveryInfo", deliveryInfo);
            }
        } catch (Exception e) {
            Map<String, Object> emptyDelivery = new HashMap<>();
            emptyDelivery.put("photoHash", "");
            emptyDelivery.put("weight", 0);
            emptyDelivery.put("timestamp", 0);
            orderDetail.put("deliveryInfo", emptyDelivery);
        }

        return orderDetail;
    }

// ... existing code ...




}
