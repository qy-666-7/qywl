// 指定Solidity版本
pragma solidity ^0.4.25;
pragma experimental ABIEncoderV2;

import "./User.sol";
import "./AggregatorInterface.sol"; // 如果文件在同一目录下


// 物流系统智能合约
contract LogisticsSystem {

    // 引入 User.sol 合约接口
    address public userContract;

    // 引入 Chainlink 预言机接口
    AggregatorInterface public timeOracle;

    // 订单状态枚举 - 定义订单在整个物流过程中的所有可能状态
    enum OrderStatus {
        Created,        // 订单已创建
        Assigned,       // 司机已分配
        InTransit1,     // 第1段运输中
        Delivered1,     // 第1段已送达
        InTransit2,     // 第2段运输中
        Delivered2,     // 第2段已送达
        InTransit3,     // 第3段运输中
        Delivered3,     // 第3段已送达
        InTransit4,     // 第4段运输中
        Delivered4,     // 第4段已送达
        InTransit5,     // 第5段运输中
        Delivered5,     // 第5段已送达
        Signed,         // 收货人已签收
        Rejected        // 收货人拒签
    }

    // 合约所有者（物流公司地址）
    address public company;
    
    // 订单计数器
    uint256 public orderCount;
    
    // 基本订单信息结构体 - 存储核心订单数据
    struct BasicOrder {
        address shipper;      // 发货人地址
        address receiver;     // 收货人地址
        OrderStatus status;   // 当前订单状态
        uint8 driverCount;    // 分配的司机数量（1-5）
    }
    
    // 司机信息结构体 - 存储分配给订单的司机地址
    struct DriverInfo {
        address driver1;  // 第1段运输司机
        address driver2;  // 第2段运输司机
        address driver3;  // 第3段运输司机
        address driver4;  // 第4段运输司机
        address driver5;  // 第5段运输司机
    }
    
    // 交付信息结构体 - 存储每段运输的详细信息
    struct DeliveryData {
        bytes32 photoHash;  // 货物照片的哈希值（用于验证）
        uint weight;        // 货物重量
        uint timestamp;     // 取货时间戳
    }
    
    // 字符串信息结构体 - 存储所有字符串类型的订单信息
    // 单独存储以优化gas使用
    struct StringInfo {
        string fromLocation;      // 发货地址
        string toLocation;        // 收货地址
        string shipperName;       // 发货人姓名
        string shipperPhone;      // 发货人电话
        string receiverName;      // 收货人姓名
        string receiverPhone;     // 收货人电话
    }
    
    // 订单状态历史记录结构体
    struct StatusHistory {
        OrderStatus status;
        uint timestamp;
    }

    // 存储映射 - 将数据分拆到多个映射中以解决堆栈深度问题
    
    // 基本订单信息映射：订单ID -> BasicOrder
    mapping(uint256 => BasicOrder) public basicOrders;
    
    // 司机信息映射：订单ID -> DriverInfo
    mapping(uint256 => DriverInfo) public driverInfos;
    
    // 字符串信息映射：订单ID -> StringInfo
    mapping(uint256 => StringInfo) public stringInfos;
    
    // 交付信息映射：订单ID -> 段号 -> DeliveryData
    // 使用嵌套映射存储每段运输的详细信息
    mapping(uint256 => mapping(uint8 => DeliveryData)) public deliveries;

    // 用户参与的订单映射：用户地址 -> 订单ID数组
    mapping(address => uint256[]) public userOrders;

    // 订单状态历史记录映射：订单ID -> 状态历史数组
    mapping(uint256 => StatusHistory[]) public orderStatusHistory;

    // 事件定义 - 用于记录重要状态变化
    
    // 订单创建事件
    event OrderCreated(uint256 orderId, address shipper);
    
    // 司机分配事件
    event OrderAssigned(uint256 orderId, uint8 count);
    
    // 取货事件
    event PickedUp(uint256 oid, uint8 seg, address driver, bytes32 hash, uint weight);
    
    // 送达事件
    event Delivered(uint256 oid, uint8 seg, address driver);
    
    // 签收事件
    event Signed(uint256 oid, address receiver);
    
    // 拒签事件
    event Rejected(uint256 oid, address receiver);

    // 状态变更事件
    event StatusChanged(uint256 orderId, OrderStatus oldStatus, OrderStatus newStatus, uint timestamp);

    // 仅公司可调用的修饰器
    modifier onlyCompany() {
        require(msg.sender == company, "Only company can call this");
        _;
    }

    // 验证用户是否为注册司机的修饰器
    modifier onlyRegisteredDriver() {
        require(isRegisteredDriver(msg.sender), "Caller is not a registered driver");
        _;
    }

    // 验证用户是否为注册用户的修饰器
    modifier onlyRegisteredUser() {
        require(isRegisteredUser(msg.sender), "Caller is not a registered user");
        _;
    }

    // 构造函数 - 部署时设置公司地址为合约部署者
    constructor(address _timeOracle) public {
        company = msg.sender;
        timeOracle = AggregatorInterface(_timeOracle);
    }

    // 设置 User.sol 合约地址（需由公司调用）
    function setUserContract(address _userContract) public onlyCompany {
        userContract = _userContract;
    }

    // 内部函数：检查用户是否为注册司机
    function isRegisteredDriver(address _user) internal view returns (bool) {
        (, User.Role role, bool isActive) = User(userContract).getUserInfo(_user);
        return isActive && role == User.Role.Driver;
    }

    // 内部函数：检查用户是否为注册用户
    function isRegisteredUser(address _user) internal view returns (bool) {
        (, , bool isActive) = User(userContract).getUserInfo(_user);
        return isActive;
    }

    // 内部函数：获取可信时间戳
    function getCurrentTimestamp() internal view returns (uint256) {
        return uint256(timeOracle.latestAnswer());
    }

    // 内部函数：记录订单状态变更历史
    function recordStatusChange(uint256 orderId, OrderStatus oldStatus, OrderStatus newStatus) internal {
        orderStatusHistory[orderId].push(StatusHistory({
            status: newStatus,
            timestamp: getCurrentTimestamp()
        }));
        emit StatusChanged(orderId, oldStatus, newStatus, getCurrentTimestamp());
    }

    // 批量创建订单
    function batchCreateOrders(
        address[] _receivers,
        string[] _fromLocations,
        string[] _toLocations,
        string[] _shipperNames,
        string[] _shipperPhones,
        string[] _receiverNames,
        string[] _receiverPhones
    ) public onlyRegisteredUser {
        require(_receivers.length == _fromLocations.length &&
                _fromLocations.length == _toLocations.length &&
                _toLocations.length == _shipperNames.length &&
                _shipperNames.length == _shipperPhones.length &&
                _shipperPhones.length == _receiverNames.length &&
                _receiverNames.length == _receiverPhones.length,
                "All arrays must have the same length");

        for (uint i = 0; i < _receivers.length; i++) {
            createOrder(_receivers[i], _fromLocations[i], _toLocations[i],
                       _shipperNames[i], _shipperPhones[i],
                       _receiverNames[i], _receiverPhones[i]);
        }
    }

    // 批量分配司机
    function batchAssignDrivers(
        uint256[] orderIds,
        address[] d1List,
        address[] d2List,
        address[] d3List,
        address[] d4List,
        address[] d5List,
        uint8[] counts
    ) public onlyCompany {
        require(orderIds.length == d1List.length &&
                d1List.length == d2List.length &&
                d2List.length == d3List.length &&
                d3List.length == d4List.length &&
                d4List.length == d5List.length &&
                d5List.length == counts.length,
                "All arrays must have the same length");

        for (uint i = 0; i < orderIds.length; i++) {
            assignDrivers(orderIds[i], d1List[i], d2List[i], d3List[i],
                         d4List[i], d5List[i], counts[i]);
        }
    }

    // 批量更新订单状态
    function batchUpdateOrderStatus(uint256[] orderIds, OrderStatus[] newStatuses) public onlyCompany {
        require(orderIds.length == newStatuses.length, "Arrays must have the same length");

        for (uint i = 0; i < orderIds.length; i++) {
            OrderStatus oldStatus = basicOrders[orderIds[i]].status;
            basicOrders[orderIds[i]].status = newStatuses[i];
            recordStatusChange(orderIds[i], oldStatus, newStatuses[i]);
        }
    }

    // 创建新订单
    function createOrder(
        address _receiver,
        string _from,
        string _to,
        string _sName,
        string _sPhone,
        string _rName,
        string _rPhone
    ) public onlyRegisteredUser {
        // 验证：收货人必须是注册用户
        require(isRegisteredUser(_receiver), "Receiver must be registered user");

        // 生成订单ID（从1开始）
        uint256 id = orderCount + 1;
        orderCount = id;

        // 存储基本订单信息
        basicOrders[id] = BasicOrder({
            shipper: msg.sender,
            receiver: _receiver,
            status: OrderStatus.Created,
            driverCount: 0  // 初始时没有分配司机
        });
        
        // 存储字符串信息
        stringInfos[id] = StringInfo({
            fromLocation: _from,
            toLocation: _to,
            shipperName: _sName,
            shipperPhone: _sPhone,
            receiverName: _rName,
            receiverPhone: _rPhone
        });

        // 记录用户参与的订单
        userOrders[msg.sender].push(id);
        userOrders[_receiver].push(id);

        // 记录初始状态变更
        recordStatusChange(id, OrderStatus.Created, OrderStatus.Created);

        // 触发订单创建事件
        emit OrderCreated(id, msg.sender);
    }

    // 为订单分配司机
    function assignDrivers(
        uint256 orderId,
        address d1,
        address d2,
        address d3,
        address d4,
        address d5,
        uint8 count
    ) public onlyCompany {
        // 验证：司机数量必须在1-5之间
        require(count > 0 && count <= 5, "Driver count must be 1-5");
        // 验证：订单必须处于"已创建"状态
        require(basicOrders[orderId].status == OrderStatus.Created, "Order must be in Created status");

        // 根据分配数量设置司机地址
        // 只验证和设置实际需要的司机
        if (count >= 1) { 
            require(isRegisteredDriver(d1), "Driver 1 must be registered");
            driverInfos[orderId].driver1 = d1; 
        }
        if (count >= 2) { 
            require(isRegisteredDriver(d2), "Driver 2 must be registered");
            driverInfos[orderId].driver2 = d2; 
        }
        if (count >= 3) { 
            require(isRegisteredDriver(d3), "Driver 3 must be registered");
            driverInfos[orderId].driver3 = d3; 
        }
        if (count >= 4) { 
            require(isRegisteredDriver(d4), "Driver 4 must be registered");
            driverInfos[orderId].driver4 = d4; 
        }
        if (count >= 5) { 
            require(isRegisteredDriver(d5), "Driver 5 must be registered");
            driverInfos[orderId].driver5 = d5; 
        }

        // 更新订单状态
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].driverCount = count;
        basicOrders[orderId].status = OrderStatus.Assigned;

        // 记录状态变更
        recordStatusChange(orderId, oldStatus, OrderStatus.Assigned);

        // 触发司机分配事件
        emit OrderAssigned(orderId, count);
    }

    // 第1段运输：司机取货
    function pickupCargo1(uint256 orderId, bytes32 photoHash, uint weight) public onlyRegisteredDriver {
        // 验证：订单必须至少有1个司机
        require(basicOrders[orderId].driverCount >= 1, "Order must have at least 1 driver");
        // 验证：调用者必须是第1段运输的司机
        require(msg.sender == driverInfos[orderId].driver1, "Only assigned driver 1 can pick up");
        // 验证：订单必须处于"已分配"状态
        require(basicOrders[orderId].status == OrderStatus.Assigned, "Order must be in Assigned status");
        
        // 存储第1段运输的交付信息
        deliveries[orderId][1] = DeliveryData(photoHash, weight, getCurrentTimestamp());
        // 更新订单状态为"第1段运输中"
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].status = OrderStatus.InTransit1;
        
        // 记录状态变更
        recordStatusChange(orderId, oldStatus, OrderStatus.InTransit1);

        // 触发取货事件
        emit PickedUp(orderId, 1, msg.sender, photoHash, weight);
    }
    
    // 第2段运输：司机取货
    function pickupCargo2(uint256 orderId, bytes32 photoHash, uint weight) public onlyRegisteredDriver {
        require(basicOrders[orderId].driverCount >= 2, "Order must have at least 2 drivers");
        require(msg.sender == driverInfos[orderId].driver2, "Only assigned driver 2 can pick up");
        // 验证：第1段必须已完成送达
        require(basicOrders[orderId].status == OrderStatus.Delivered1, "Previous segment must be delivered");
        
        deliveries[orderId][2] = DeliveryData(photoHash, weight, getCurrentTimestamp());
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].status = OrderStatus.InTransit2;
        
        recordStatusChange(orderId, oldStatus, OrderStatus.InTransit2);

        emit PickedUp(orderId, 2, msg.sender, photoHash, weight);
    }
    
    // 第3段运输：司机取货
    function pickupCargo3(uint256 orderId, bytes32 photoHash, uint weight) public onlyRegisteredDriver {
        require(basicOrders[orderId].driverCount >= 3, "Order must have at least 3 drivers");
        require(msg.sender == driverInfos[orderId].driver3, "Only assigned driver 3 can pick up");
        require(basicOrders[orderId].status == OrderStatus.Delivered2, "Previous segment must be delivered");
        
        deliveries[orderId][3] = DeliveryData(photoHash, weight, getCurrentTimestamp());
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].status = OrderStatus.InTransit3;
        
        recordStatusChange(orderId, oldStatus, OrderStatus.InTransit3);

        emit PickedUp(orderId, 3, msg.sender, photoHash, weight);
    }
    
    // 第4段运输：司机取货
    function pickupCargo4(uint256 orderId, bytes32 photoHash, uint weight) public onlyRegisteredDriver {
        require(basicOrders[orderId].driverCount >= 4, "Order must have at least 4 drivers");
        require(msg.sender == driverInfos[orderId].driver4, "Only assigned driver 4 can pick up");
        require(basicOrders[orderId].status == OrderStatus.Delivered3, "Previous segment must be delivered");
        
        deliveries[orderId][4] = DeliveryData(photoHash, weight, getCurrentTimestamp());
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].status = OrderStatus.InTransit4;
        
        recordStatusChange(orderId, oldStatus, OrderStatus.InTransit4);

        emit PickedUp(orderId, 4, msg.sender, photoHash, weight);
    }
    
    // 第5段运输：司机取货
    function pickupCargo5(uint256 orderId, bytes32 photoHash, uint weight) public onlyRegisteredDriver {
        require(basicOrders[orderId].driverCount >= 5, "Order must have at least 5 drivers");
        require(msg.sender == driverInfos[orderId].driver5, "Only assigned driver 5 can pick up");
        require(basicOrders[orderId].status == OrderStatus.Delivered4, "Previous segment must be delivered");
        
        deliveries[orderId][5] = DeliveryData(photoHash, weight, getCurrentTimestamp());
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].status = OrderStatus.InTransit5;
        
        recordStatusChange(orderId, oldStatus, OrderStatus.InTransit5);

        emit PickedUp(orderId, 5, msg.sender, photoHash, weight);
    }

    // 第1段运输：标记为已送达
    function markDelivered1(uint256 orderId) public onlyRegisteredDriver {
        require(basicOrders[orderId].driverCount >= 1, "Order must have at least 1 driver");
        require(msg.sender == driverInfos[orderId].driver1, "Only assigned driver 1 can mark delivered");
        // 验证：订单必须处于"第1段运输中"状态
        require(basicOrders[orderId].status == OrderStatus.InTransit1, "Order must be in InTransit1 status");
        
        // 更新订单状态为"第1段已送达"
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].status = OrderStatus.Delivered1;
        recordStatusChange(orderId, oldStatus, OrderStatus.Delivered1);
        emit Delivered(orderId, 1, msg.sender);
    }
    
    // 第2段运输：标记为已送达
    function markDelivered2(uint256 orderId) public onlyRegisteredDriver {
        require(basicOrders[orderId].driverCount >= 2, "Order must have at least 2 drivers");
        require(msg.sender == driverInfos[orderId].driver2, "Only assigned driver 2 can mark delivered");
        require(basicOrders[orderId].status == OrderStatus.InTransit2, "Order must be in InTransit2 status");
        
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].status = OrderStatus.Delivered2;
        recordStatusChange(orderId, oldStatus, OrderStatus.Delivered2);
        emit Delivered(orderId, 2, msg.sender);
    }
    
    // 第3段运输：标记为已送达
    function markDelivered3(uint256 orderId) public onlyRegisteredDriver {
        require(basicOrders[orderId].driverCount >= 3, "Order must have at least 3 drivers");
        require(msg.sender == driverInfos[orderId].driver3, "Only assigned driver 3 can mark delivered");
        require(basicOrders[orderId].status == OrderStatus.InTransit3, "Order must be in InTransit3 status");
        
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].status = OrderStatus.Delivered3;
        recordStatusChange(orderId, oldStatus, OrderStatus.Delivered3);
        emit Delivered(orderId, 3, msg.sender);
    }
    
    // 第4段运输：标记为已送达
    function markDelivered4(uint256 orderId) public onlyRegisteredDriver {
        require(basicOrders[orderId].driverCount >= 4, "Order must have at least 4 drivers");
        require(msg.sender == driverInfos[orderId].driver4, "Only assigned driver 4 can mark delivered");
        require(basicOrders[orderId].status == OrderStatus.InTransit4, "Order must be in InTransit4 status");
        
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].status = OrderStatus.Delivered4;
        recordStatusChange(orderId, oldStatus, OrderStatus.Delivered4);
        emit Delivered(orderId, 4, msg.sender);
    }
    
    // 第5段运输：标记为已送达
    function markDelivered5(uint256 orderId) public onlyRegisteredDriver {
        require(basicOrders[orderId].driverCount >= 5, "Order must have at least 5 drivers");
        require(msg.sender == driverInfos[orderId].driver5, "Only assigned driver 5 can mark delivered");
        require(basicOrders[orderId].status == OrderStatus.InTransit5, "Order must be in InTransit5 status");
        
        OrderStatus oldStatus = basicOrders[orderId].status;
        basicOrders[orderId].status = OrderStatus.Delivered5;
        recordStatusChange(orderId, oldStatus, OrderStatus.Delivered5);
        emit Delivered(orderId, 5, msg.sender);
    }

    // 收货人确认收货（签收或拒签）
    function confirmReceipt(uint256 orderId, bool accept) public {
        // 验证：调用者必须是订单的收货人
        require(msg.sender == basicOrders[orderId].receiver, "Only receiver can confirm receipt");
        
        // 获取订单的司机数量和当前状态
        uint8 count = basicOrders[orderId].driverCount;
        OrderStatus s = basicOrders[orderId].status;
        
        // 验证订单是否处于正确的"已送达"状态
        // 根据实际分配的司机数量，验证对应的送达状态
        bool valid = false;
        if (count == 1 && s == OrderStatus.Delivered1) valid = true;
        else if (count == 2 && s == OrderStatus.Delivered2) valid = true;
        else if (count == 3 && s == OrderStatus.Delivered3) valid = true;
        else if (count == 4 && s == OrderStatus.Delivered4) valid = true;
        else if (count == 5 && s == OrderStatus.Delivered5) valid = true;
        
        require(valid, "Order must be in final delivered status");
        
        // 根据收货人的选择更新订单状态
        OrderStatus oldStatus = basicOrders[orderId].status;
        if (accept) {
            basicOrders[orderId].status = OrderStatus.Signed;
            recordStatusChange(orderId, oldStatus, OrderStatus.Signed);
            emit Signed(orderId, msg.sender);
        } else {
            basicOrders[orderId].status = OrderStatus.Rejected;
            recordStatusChange(orderId, oldStatus, OrderStatus.Rejected);
            emit Rejected(orderId, msg.sender);
        }
    }

    // ============== 查询函数 ==============
    
    // 获取指定订单和运输段的照片哈希
    function getDeliveryPhotoHash(uint256 oid, uint8 seg) public view returns (bytes32) {
        return deliveries[oid][seg].photoHash;
    }

    // 获取指定订单和运输段的货物重量
    function getDeliveryWeight(uint256 oid, uint8 seg) public view returns (uint) {
        return deliveries[oid][seg].weight;
    }

    // 获取指定订单和运输段的取货时间
    function getDeliveryTime(uint256 oid, uint8 seg) public view returns (uint) {
        return deliveries[oid][seg].timestamp;
    }
    
    // 检查指定订单和运输段是否存在交付记录
    function getDeliveryExists(uint256 oid, uint8 seg) public view returns (bool) {
        return deliveries[oid][seg].timestamp > 0;
    }
    
    // 获取指定订单和运输段的司机地址
    function getDriver(uint256 orderId, uint8 seg) public view returns (address) {
        // 根据段号返回对应的司机地址
        if (seg == 1) return driverInfos[orderId].driver1;
        if (seg == 2) return driverInfos[orderId].driver2;
        if (seg == 3) return driverInfos[orderId].driver3;
        if (seg == 4) return driverInfos[orderId].driver4;
        return driverInfos[orderId].driver5;
    }

    // 获取用户参与的所有订单
    function getUserOrders(address user) public view returns (uint256[] memory) {
        return userOrders[user];
    }

    // 获取订单状态历史记录
    function getOrderStatusHistory(uint256 orderId) public view returns (StatusHistory[] memory) {
        return orderStatusHistory[orderId];
    }

    // 获取订单总数
    function getOrderCount() public view returns (uint256) {
        return orderCount;
    }
}