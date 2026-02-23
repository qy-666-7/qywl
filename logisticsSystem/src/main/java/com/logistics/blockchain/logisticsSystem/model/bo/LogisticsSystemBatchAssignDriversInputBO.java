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
public class LogisticsSystemBatchAssignDriversInputBO {
  private List<BigInteger> orderIds;

  private List<String> d1List;

  private List<String> d2List;

  private List<String> d3List;

  private List<String> d4List;

  private List<String> d5List;

  private List<BigInteger> counts;

  public List<Object> toArgs() {
    List args = new ArrayList();
    args.add(orderIds);
    args.add(d1List);
    args.add(d2List);
    args.add(d3List);
    args.add(d4List);
    args.add(d5List);
    args.add(counts);
    return args;
  }
}
