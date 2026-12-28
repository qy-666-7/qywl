package com.logistics.blockchain.logisticsSystem.model.bo;

import java.lang.Object;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LogisticsSystemBatchUpdateOrderStatusInputBO {
  private List<BigInteger> orderIds;

  private List<BigInteger> newStatuses;

  public List<Object> toArgs() {
    List args = new ArrayList();
    args.add(orderIds);
    args.add(newStatuses);
    return args;
  }
}
