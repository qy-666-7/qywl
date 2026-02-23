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
      AggregatorInterfaceAbi = org.apache.commons.io.IOUtils.toString(Thread.currentThread().getContextClassLoader().getResource("abi/AggregatorInterface.abi"));
      AggregatorInterfaceBinary = org.apache.commons.io.IOUtils.toString(Thread.currentThread().getContextClassLoader().getResource("bin/ecc/AggregatorInterface.bin"));
      AggregatorInterfaceGmBinary = org.apache.commons.io.IOUtils.toString(Thread.currentThread().getContextClassLoader().getResource("bin/sm/AggregatorInterface.bin"));
      LogisticsSystemAbi = org.apache.commons.io.IOUtils.toString(Thread.currentThread().getContextClassLoader().getResource("abi/LogisticsSystem.abi"));
      LogisticsSystemBinary = org.apache.commons.io.IOUtils.toString(Thread.currentThread().getContextClassLoader().getResource("bin/ecc/LogisticsSystem.bin"));
      LogisticsSystemGmBinary = org.apache.commons.io.IOUtils.toString(Thread.currentThread().getContextClassLoader().getResource("bin/sm/LogisticsSystem.bin"));
      UserAbi = org.apache.commons.io.IOUtils.toString(Thread.currentThread().getContextClassLoader().getResource("abi/User.abi"));
      UserBinary = org.apache.commons.io.IOUtils.toString(Thread.currentThread().getContextClassLoader().getResource("bin/ecc/User.bin"));
      UserGmBinary = org.apache.commons.io.IOUtils.toString(Thread.currentThread().getContextClassLoader().getResource("bin/sm/User.bin"));
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }
}
