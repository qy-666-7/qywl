pragma solidity ^0.4.25;

/**
 * @title User
 * @dev 用户管理合约，提供用户注册、登录、激活、停用等功能
 */
contract User {
    /**
     * @notice 用户角色枚举
     * @dev 定义三种用户角色：老板(Boss)、司机(Driver)、普通用户(RegularUser)
     */
    enum Role { Boss, Driver, RegularUser }

    /**
     * @notice 用户信息结构体
     * @dev 存储用户的基本信息，包括姓名、邮箱、角色和激活状态
     */
    struct UserInfo {
        string name;        // 用户姓名
        string email;       // 用户邮箱
        Role role;          // 用户角色
        bool isActive;      // 用户是否激活
    }

    // 存储用户地址到用户信息的映射
    mapping(address => UserInfo) private users;

    // 存储邮箱到是否存在标记的映射，用于邮箱唯一性验证
    mapping(string => bool) private emailExists;

    // 存储老板地址
    address private boss;

    /**
     * @notice 仅老板可调用的修饰器
     * @dev 验证调用者是否为老板角色
     */
    modifier onlyBoss() {
        require(msg.sender == boss, "权限不足");
        _;
    }

    /**
     * @notice 仅激活用户可调用的修饰器
     * @dev 验证调用者是否为已激活的用户
     */
    modifier onlyActiveUser() {
        require(users[msg.sender].isActive, "用户未激活");
        _;
    }

    /**
     * @notice 构造函数
     * @dev 部署合约时自动执行，将部署者设为老板并初始化老板用户信息
     */
    constructor() public {
        boss = msg.sender;
        users[boss] = UserInfo("Boss", "", Role.Boss, true);
    }

    /**
     * @notice 用户注册函数
     * @dev 允许新用户注册，需要提供姓名、邮箱和角色信息
     * @param _name 用户姓名
     * @param _email 用户邮箱
     * @param _role 用户角色
     */
    function register(string memory _name, string memory _email, Role _role) public {
        require(!users[msg.sender].isActive, "用户已注册");
        require(_role != Role.Boss, "不能注册为Boss角色");
        require(!emailExists[_email], "邮箱已被使用");

        users[msg.sender] = UserInfo(_name, _email, _role, true);
        emailExists[_email] = true;
    }

    /**
     * @notice 用户登录函数
     * @dev 已激活用户可以登录，返回用户姓名和角色
     * @return 用户姓名和角色
     */
    function login() public view onlyActiveUser returns (string memory, Role) {
        UserInfo storage user = users[msg.sender];
        return (user.name, user.role);
    }

    /**
     * @notice 停用用户函数
     * @dev 仅老板可以调用，用于停用指定用户
     * @param _user 需要停用的用户地址
     */
    function deactivateUser(address _user) public onlyBoss {
        users[_user].isActive = false;
    }

    /**
     * @notice 激活用户函数
     * @dev 仅老板可以调用，用于激活指定用户
     * @param _user 需要激活的用户地址
     */
    function activateUser(address _user) public onlyBoss {
        users[_user].isActive = true;
    }

    /**
     * @notice 获取用户角色函数
     * @dev 仅老板可以调用，用于查询指定用户的角色
     * @param _user 需要查询的用户地址
     * @return 用户角色
     */
    function getRole(address _user) public view onlyBoss returns (Role) {
        return users[_user].role;
    }

    /**
     * @notice 获取用户信息函数
     * @dev 查询指定用户的完整信息，包括姓名、邮箱、角色和激活状态
     * @param _user 需要查询的用户地址
     * @return 用户姓名、角色和激活状态
     */
    function getUserInfo(address _user) public view returns (string memory name, string memory email,Role role, bool isActive) {
        UserInfo storage user = users[_user];
        return (user.name,user.email, user.role, user.isActive);
    }
}
