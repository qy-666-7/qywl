package com.logistics.blockchain.logisticsSystem.constants;

import java.lang.Exception;
import java.lang.RuntimeException;
import java.lang.String;

public class ContractConstants {
  public static String AggregatorInterfaceAbi;

  public static String AggregatorInterfaceBinary;

  public static String AggregatorInterfaceGmBinary;

  public static String LogisticsSystemAbi;

  public static String LogisticsSystemBinary;

  public static String LogisticsSystemGmBinary;

  public static String UserAbi;

  public static String UserBinary;

  public static String UserGmBinary;

  static {
    try {
      System.out.println("=== 开始加载合约常量 ===");

      // 加载 ABI 文件
      AggregatorInterfaceAbi = org.apache.commons.io.IOUtils.toString(
              Thread.currentThread().getContextClassLoader().getResource("abi/AggregatorInterface.abi"));
      System.out.println("✅ AggregatorInterface.abi 加载成功");

      LogisticsSystemAbi = org.apache.commons.io.IOUtils.toString(
              Thread.currentThread().getContextClassLoader().getResource("abi/LogisticsSystem.abi"));
      System.out.println("✅ LogisticsSystem.abi 加载成功");

      UserAbi = org.apache.commons.io.IOUtils.toString(
              Thread.currentThread().getContextClassLoader().getResource("abi/User.abi"));
      System.out.println("✅ User.abi 加载成功");

      // 尝试加载 BIN 文件（如果存在）
      try {
        AggregatorInterfaceBinary = org.apache.commons.io.IOUtils.toString(
                Thread.currentThread().getContextClassLoader().getResource("bin/ecc/AggregatorInterface.bin"));
        System.out.println("✅ AggregatorInterface.bin (ecc) 加载成功");
      } catch (Exception e) {
        System.out.println("⚠️ AggregatorInterface.bin (ecc) 不存在（正常，因为是接口）");
        AggregatorInterfaceBinary = "";
      }

      try {
        LogisticsSystemBinary = org.apache.commons.io.IOUtils.toString(
                Thread.currentThread().getContextClassLoader().getResource("bin/ecc/LogisticsSystem.bin"));
        System.out.println("✅ LogisticsSystem.bin (ecc) 加载成功");
      } catch (Exception e) {
        System.err.println("❌ LogisticsSystem.bin (ecc) 加载失败!");
        throw e;
      }

      try {
        UserBinary = org.apache.commons.io.IOUtils.toString(
                Thread.currentThread().getContextClassLoader().getResource("bin/ecc/User.bin"));
        System.out.println("✅ User.bin (ecc) 加载成功");
      } catch (Exception e) {
        System.err.println("❌ User.bin (ecc) 加载失败!");
        throw e;
      }

      // GM 版本的 BIN 文件（可选）
      try {
        AggregatorInterfaceGmBinary = org.apache.commons.io.IOUtils.toString(
                Thread.currentThread().getContextClassLoader().getResource("bin/sm/AggregatorInterface.bin"));
      } catch (Exception e) {
        AggregatorInterfaceGmBinary = "";
      }

      try {
        LogisticsSystemGmBinary = org.apache.commons.io.IOUtils.toString(
                Thread.currentThread().getContextClassLoader().getResource("bin/sm/LogisticsSystem.bin"));
      } catch (Exception e) {
        LogisticsSystemGmBinary = "";
      }

      try {
        UserGmBinary = org.apache.commons.io.IOUtils.toString(
                Thread.currentThread().getContextClassLoader().getResource("bin/sm/User.bin"));
      } catch (Exception e) {
        UserGmBinary = "";
      }

      System.out.println("=== 合约常量加载完成 ===");

    } catch (Exception e) {
      System.err.println("❌ 合约常量加载失败：" + e.getMessage());
      e.printStackTrace();
      throw new RuntimeException("Failed to load contract constants", e);
    }
  }
}
