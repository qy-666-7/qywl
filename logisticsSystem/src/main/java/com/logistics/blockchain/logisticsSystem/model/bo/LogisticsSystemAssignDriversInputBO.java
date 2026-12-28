package com.logistics.blockchain.logisticsSystem.model.bo;

import java.lang.Object;
import java.lang.String;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LogisticsSystemAssignDriversInputBO {
  private BigInteger orderId;

  private String d1;

  private String d2;

  private String d3;

  private String d4;

  private String d5;

  private BigInteger count;

  public List<Object> toArgs() {
    List args = new ArrayList();
    args.add(orderId);
    args.add(d1);
    args.add(d2);
    args.add(d3);
    args.add(d4);
    args.add(d5);
    args.add(count);
    return args;
  }
}
