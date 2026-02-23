package com.logistics.blockchain.logisticsSystem.model.bo;

import java.lang.Object;
import java.lang.String;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LogisticsSystemCtorBO {
  private String _timeOracle;

  public List<Object> toArgs() {
    List args = new ArrayList();
    args.add(_timeOracle);
    return args;
  }
}
