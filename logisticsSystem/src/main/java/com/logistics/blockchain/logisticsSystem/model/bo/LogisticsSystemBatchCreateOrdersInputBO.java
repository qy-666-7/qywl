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
public class LogisticsSystemBatchCreateOrdersInputBO {
  private List<String> _receivers;

  private List<String> _fromLocations;

  private List<String> _toLocations;

  private List<String> _shipperNames;

  private List<String> _shipperPhones;

  private List<String> _receiverNames;

  private List<String> _receiverPhones;

  public List<Object> toArgs() {
    List args = new ArrayList();
    args.add(_receivers);
    args.add(_fromLocations);
    args.add(_toLocations);
    args.add(_shipperNames);
    args.add(_shipperPhones);
    args.add(_receiverNames);
    args.add(_receiverPhones);
    return args;
  }
}
