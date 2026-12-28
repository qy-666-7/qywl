<script>
import authService from '@/services/authService'

export default {
  name: 'DriverHistory',
  data() {
    return {
      window: window, // 添加window引用
      orders: [],           // 订单列表
      orderCount: 0,        // 订单总数
      loading: false,       // 加载状态
      error: '',            // 错误信息
      selectedOrder: null,  // 选中的订单
      showOrderModal: false, // 显示订单详情模态框
      apiBaseUrl: 'http://localhost:8080', // API 基础地址
      isDataLoading: false,  // 数据加载状态标志
      refreshTimeout: null,  // 防止重复刷新的定时器
      loadedOrderIds: new Set(), // 已加载的订单ID集合，防止重复加载
      selectedDriver: null,  // 选中的司机
      showDriverModal: false, // 显示司机详情模态框
      driverLoading: false,   // 司机信息加载状态
      deliveryInfo: null,    // 司机交付信息
      currentDriverAddress: '', // 当前登录司机的地址

      // 确认取货相关
      showPickupModal: false,
      pickupFormData: {
        orderId: null,
        photo: null,
        photoHash: '',
        weight: '',
        cargoImage: null
      },
      pickupLoading: false,

      // 确认送达相关
      showDeliveryModal: false,
      deliveryFormData: {
        orderId: null
      },
      deliveryLoading: false
    }
  },
  computed: {
    // 过滤后的订单列表 - 只显示包含当前司机地址且司机可见状态的订单
    filteredOrders() {
      let filtered = this.orders;

      // 过滤只包含当前司机地址且司机可见状态的订单
      if (this.currentDriverAddress) {
        filtered = filtered.filter(order =>
            order.drivers && order.drivers.some(driver =>
              driver.address.toLowerCase() === this.currentDriverAddress.toLowerCase()
            ) && this.isDriverVisibleStatus(order.status)
        );
      }

      return filtered;
    }

  },
  mounted() {
    console.log('DriverHistory组件挂载')
    this.getCurrentDriverAddress()
    this.loadOrderData()
  },
  beforeUnmount() {
    // 组件卸载前清理定时器
    if (this.refreshTimeout) {
      clearTimeout(this.refreshTimeout)
    }
  },
  methods: {
    // 判断订单状态是否对司机可见
    isDriverVisibleStatus(status) {
      // 司机只能看到运输阶段及之后的状态
      const visibleStatuses = [
        'assigned', 'intransit1', 'delivered1', 'intransit2', 'delivered2',
        'intransit3', 'delivered3', 'intransit4', 'delivered4', 'intransit5',
        'delivered5', 'signed', 'rejected'
      ];
      return visibleStatuses.includes(status);
    },

    // 判断是否可以确认取货 - 加强司机身份验证
    canPickupOrder(order) {
      // 1. 检查订单是否包含当前司机
      const hasCurrentDriver = order.drivers && order.drivers.some(driver =>
        driver.address.toLowerCase() === this.currentDriverAddress.toLowerCase()
      );

      if (!hasCurrentDriver) {
        console.log('当前司机不在订单司机列表中');
        return false;
      }

      // 2. 获取当前司机在订单中的索引
      const currentDriverIndex = order.drivers.findIndex(driver =>
        driver.address.toLowerCase() === this.currentDriverAddress.toLowerCase()
      );

      if (currentDriverIndex === -1) {
        console.log('无法找到当前司机在订单中的位置');
        return false;
      }

      // 3. 根据司机索引判断对应的状态
      const driverPickupStatuses = [
        'assigned',    // 第1个司机 - 订单已分配
        'delivered1',  // 第2个司机 - 第1段已送达
        'delivered2',  // 第3个司机 - 第2段已送达
        'delivered3',  // 第4个司机 - 第3段已送达
        'delivered4'   // 第5个司机 - 第4段已送达
      ];

      const expectedStatus = driverPickupStatuses[currentDriverIndex];
      const canOperate = order.status === expectedStatus;

      console.log(`司机${currentDriverIndex + 1}检查取货权限:`, {
        currentStatus: order.status,
        expectedStatus: expectedStatus,
        canOperate: canOperate,
        driverIndex: currentDriverIndex
      });

      return canOperate;
    },


// 判断是否可以确认送达 - 加强司机身份验证
    canDeliverOrder(order) {
      // 1. 检查订单是否包含当前司机
      const hasCurrentDriver = order.drivers && order.drivers.some(driver =>
        driver.address.toLowerCase() === this.currentDriverAddress.toLowerCase()
      );

      if (!hasCurrentDriver) {
        console.log('当前司机不在订单司机列表中');
        return false;
      }

      // 2. 获取当前司机在订单中的索引
      const currentDriverIndex = order.drivers.findIndex(driver =>
        driver.address.toLowerCase() === this.currentDriverAddress.toLowerCase()
      );

      if (currentDriverIndex === -1) {
        console.log('无法找到当前司机在订单中的位置');
        return false;
      }

      // 3. 根据司机索引判断对应的运输状态
      const driverInTransitStatuses = [
        'intransit1', // 第1个司机 - 第1段运输中
        'intransit2', // 第2个司机 - 第2段运输中
        'intransit3', // 第3个司机 - 第3段运输中
        'intransit4', // 第4个司机 - 第4段运输中
        'intransit5'  // 第5个司机 - 第5段运输中
      ];

      const expectedStatus = driverInTransitStatuses[currentDriverIndex];
      const canOperate = order.status === expectedStatus;

      console.log(`司机${currentDriverIndex + 1}检查送达权限:`, {
        currentStatus: order.status,
        expectedStatus: expectedStatus,
        canOperate: canOperate,
        driverIndex: currentDriverIndex
      });

      return canOperate;
    },





    // 打开确认取货模态框 - 添加额外验证
    openPickupModal(order) {
      // 再次验证司机权限
      if (!this.canPickupOrder(order)) {
        alert('您当前无权对此订单进行取货操作！');
        return;
      }
      this.selectedOrder = order;

      this.pickupFormData.orderId = order.id;
      this.pickupFormData.photo = null;
      this.pickupFormData.photoHash = '';
      this.pickupFormData.weight = '';
      this.pickupFormData.cargoImage = null;
      this.showPickupModal = true;
    },

    // 打开确认送达模态框 - 添加额外验证
    openDeliveryModal(order) {
      // 再次验证司机权限
      if (!this.canDeliverOrder(order)) {
        alert('您当前无权对此订单进行送达操作！');
        return;
      }
      this.selectedOrder = order;

      this.deliveryFormData.orderId = order.id;
      this.showDeliveryModal = true;
    },

    // 处理图片文件选择
    handlePhotoUpload(event, type) {
      const file = event.target.files[0];
      if (!file) return;

      // 验证文件类型
      if (!file.type.startsWith('image/')) {
        alert('请选择图片文件');
        return;
      }

      // 验证文件大小 (5MB限制)
      if (file.size > 5 * 1024 * 1024) {
        alert('图片文件不能超过5MB');
        return;
      }

      if (type === 'pickup') {
        this.pickupFormData.cargoImage = file;
      } else {
        this.deliveryFormData.cargoImage = file;
      }

      // 计算SHA256哈希
      this.calculateFileHash(file, type);
    },

    // 计算文件SHA256哈希
    async calculateFileHash(file, type) {
      try {
        const arrayBuffer = await file.arrayBuffer();
        const hashBuffer = await crypto.subtle.digest('SHA-256', arrayBuffer);
        const hashArray = Array.from(new Uint8Array(hashBuffer));
        const hashHex = hashArray.map(b => b.toString(16).padStart(2, '0')).join('');

        if (type === 'pickup') {
          this.pickupFormData.photoHash = hashHex;
        } else {
          this.deliveryFormData.photoHash = hashHex;
        }
      } catch (error) {
        console.error('计算文件哈希失败:', error);
        alert('计算文件哈希失败');
      }
    },

    // 将十六进制字符串转换为字节数组
    hexToBytes(hexString) {
      const bytes = [];
      for (let i = 0; i < hexString.length; i += 2) {
        bytes.push(parseInt(hexString.substr(i, 2), 16));
      }
      return new Uint8Array(bytes);
    },

    // ========== 新增：独立的取货接口调用函数 ==========
    /**
     * 取货接口调用函数
     * @param {string|number} orderId - 订单ID
     * @param {File} photoFile - 照片文件
     * @param {string|number} weight - 货物重量
     * @param {number} segment - 运输段号(1-5)，默认为1
     * @returns {Promise<object>} 取货结果
     */
    async pickupCargo(orderId, photoFile, weight, segment = 1) {
      try {
        // 1. 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录');
        }

        // 2. 验证参数
        if (!orderId || !photoFile || !weight) {
          throw new Error('订单 ID、照片和重量不能为空');
        }

        if (segment < 1 || segment > 5) {
          throw new Error('运输段号必须在 1-5 之间');
        }

        // 3. 上传照片并获取哈希值
        const photoHashResult = await this.uploadPhotoAndGetHash(photoFile, segment, orderId);

        // 4. 构造请求数据
        const requestData = {
          orderId: parseInt(orderId),
          photoHash: photoHashResult.hashArray,
          weight: parseFloat(weight),
          driverAddress: this.currentDriverAddress
        };

        // 5. 使用 apiClient 调用对应的取货接口
        const apiClient = authService.getApiClient()
        const endpoint = `/logistics/pickupCargo${segment}`;

        console.log('调用取货接口:', {
          url: endpoint,
          data: requestData,
          segment: segment
        });

        const response = await apiClient.post(endpoint, requestData, {
          timeout: 10000
        });

        const result = response.data;

        if (result && result.code === '0') {
          console.log('取货成功:', result.data);
          return result.data;
        } else {
          throw new Error(result.message || '取货失败');
        }

      } catch (error) {
        console.error('取货接口调用失败:', error);
        throw error;
      }
    },

    /**
     * 上传照片并获取哈希值
     * @param {File} photoFile - 照片文件
     * @param {number} segment - 运输段号(1-5)
     * @param {string|number} orderId - 订单ID
     * @returns {Promise<string>} 照片的SHA256哈希值(字节数组格式)
     */
    async uploadPhotoAndGetHash(photoFile, segment = 1, orderId = '') {
      try {
        // 1. 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录');
        }

        // 2. 获取认证信息
        const privateKey = authService.getUserPrivateKey();
        const userAddress = authService.getUserAddress();
        const token = localStorage.getItem('authToken');

        // 3. 计算文件 SHA256 哈希（上传前计算，用于链上存储和图片检索）
        const arrayBuffer = await photoFile.arrayBuffer();
        const hashBuffer = await crypto.subtle.digest('SHA-256', arrayBuffer);
        const hashArray = Array.from(new Uint8Array(hashBuffer));
        const hashHex = hashArray.map(b => b.toString(16).padStart(2, '0')).join('');

        // 4. 上传照片（附带 photoHash，后端会保存副本以便后续检索）
        const formData = new FormData();
        const fileName = `${orderId}-segment${segment}-${Date.now()}.jpg`;
        const renamedFile = new File([photoFile], fileName, {
          type: photoFile.type
        });

        formData.append('file', renamedFile);
        formData.append('photoHash', hashHex);

        console.log('准备上传图片:', {
          fileName: renamedFile.name,
          fileSize: renamedFile.size,
          fileType: renamedFile.type,
          photoHash: hashHex
        });

        // 5. 使用 fetch API 进行文件上传
        const uploadUrl = `${this.apiBaseUrl}/logistics/upload/image`;

        const response = await fetch(uploadUrl, {
          method: 'POST',
          headers: {
            'Authorization': `Bearer ${token}`,
            'X-Private-Key': privateKey,
            'X-User-Address': userAddress
          },
          body: formData,
          signal: AbortSignal.timeout(30000)
        });

        const uploadResponse = await response.json();

        if (uploadResponse && uploadResponse.code === '0') {
          console.log('图片上传成功:', uploadResponse);
        } else {
          throw new Error(uploadResponse?.message || '图片上传失败');
        }

        console.log('生成的照片哈希:', hashArray);
        return { hashArray, hashHex };

      } catch (error) {
        console.error('上传照片并获取哈希失败:', error);
        if (error.name === 'TimeoutError') {
          throw new Error('上传超时，请重试');
        }
        throw new Error('处理照片失败：' + (error.message || '未知错误'));
      }
    },
// ... existing code ...



    // 确认取货 - 添加司机身份验证
    async confirmPickup() {
      if (!this.pickupFormData.weight || !this.pickupFormData.cargoImage || !this.pickupFormData.photoHash) {
        alert('请填写完整信息并上传图片');
        return;
      }

      // 验证当前选中订单的司机权限
      if (this.selectedOrder && !this.canPickupOrder(this.selectedOrder)) {
        alert('您当前无权对此订单进行取货操作！');
        return;
      }

      this.pickupLoading = true;
      try {
        // 使用新的独立函数进行取货操作
        const driverIndex = this.getSelectedOrderDriverIndex();
        const segment = driverIndex + 1; // 运输段号从1开始

        // 再次验证司机身份
        if (this.selectedOrder) {
          const currentDriverIndex = this.selectedOrder.drivers.findIndex(driver =>
            driver.address.toLowerCase() === this.currentDriverAddress.toLowerCase()
          );

          if (currentDriverIndex !== driverIndex) {
            throw new Error('司机身份验证失败');
          }
        }

        await this.pickupCargo(
          this.pickupFormData.orderId,
          this.pickupFormData.cargoImage,
          this.pickupFormData.weight,
          segment
        );

        alert('取货确认成功！');
        this.showPickupModal = false;
        this.loadOrderData();

      } catch (error) {
        console.error('取货确认失败:', error);
        alert('取货确认失败: ' + (error.response?.data?.message || error.message));
      } finally {
        this.pickupLoading = false;
      }
    },

    // 添加获取当前司机在订单中索引的方法
    getSelectedOrderDriverIndex() {
      if (!this.selectedOrder || !this.currentDriverAddress) {
        return 0;
      }

      const driverIndex = this.selectedOrder.drivers.findIndex(driver =>
        driver.address.toLowerCase() === this.currentDriverAddress.toLowerCase()
      );

      return driverIndex >= 0 ? driverIndex : 0;
    },

    // 确认送达 - 添加司机身份验证
    async confirmDelivery() {
      this.deliveryLoading = true;
      try {
        // 验证当前选中订单的司机权限
        if (this.selectedOrder && !this.canDeliverOrder(this.selectedOrder)) {
          throw new Error('您当前无权对此订单进行送达操作！');
        }

        // 获取当前司机在订单中的索引
        const driverIndex = this.getSelectedOrderDriverIndex();
        const segment = driverIndex + 1;

        // 再次验证司机身份
        if (this.selectedOrder) {
          const currentDriverIndex = this.selectedOrder.drivers.findIndex(driver =>
            driver.address.toLowerCase() === this.currentDriverAddress.toLowerCase()
          );

          if (currentDriverIndex !== driverIndex) {
            throw new Error('司机身份验证失败');
          }
        }

        // 准备送达数据
        const deliveryData = {
          orderId: this.deliveryFormData.orderId,
          driverAddress: this.currentDriverAddress
        };

        // 调用对应的送达 API
        const endpoint = `/logistics/markDelivered${segment}`;
        console.log('发送送达请求到:', endpoint);
        console.log('请求数据:', deliveryData);

        const apiClient = authService.getApiClient()
        const response = await apiClient.post(endpoint, deliveryData, {
          timeout: 10000
        });

        if (response.data && response.data.code === '0') {
          alert('送达确认成功！');
          this.showDeliveryModal = false;
          this.loadOrderData();
        } else {
          throw new Error(response.data?.message || '送达确认失败');
        }

      } catch (error) {
        console.error('送达确认失败:', error);
        alert('送达确认失败：' + (error.response?.data?.message || error.message));
      } finally {
        this.deliveryLoading = false;
      }
    },

    // 关闭取货模态框
    closePickupModal() {
      this.showPickupModal = false;
      this.pickupFormData = {
        orderId: null,
        photo: null,
        photoHash: '',
        weight: '',
        cargoImage: null
      };
    },

    // 关闭送达模态框
    closeDeliveryModal() {
      this.showDeliveryModal = false;
      this.deliveryFormData = {
        orderId: null
      };
    },

    // 获取当前登录司机的地址
    getCurrentDriverAddress() {
      const user = JSON.parse(localStorage.getItem('userInfo') || '{}')
      this.currentDriverAddress = user.address || localStorage.getItem('userAddress') || ''

      console.log('=== 司机信息调试 ===')
      console.log('localStorage userAddress:', localStorage.getItem('userAddress'))
      console.log('localStorage userInfo:', localStorage.getItem('userInfo'))
      console.log('解析后的 currentDriverAddress:', this.currentDriverAddress)
      console.log('authToken:', localStorage.getItem('authToken'))

      if (!this.currentDriverAddress) {
        this.error = '未检测到司机信息，请重新登录'
        setTimeout(() => {
          this.$router.push('/login')
        }, 2000)
      }
    },

    // 加载订单数据（总数和列表）
    async loadOrderData() {
      // 防止重复加载
      if (this.isDataLoading) {
        console.log('数据正在加载中，跳过本次请求')
        return
      }

      console.log('开始加载订单数据...')
      this.isDataLoading = true
      this.loading = true
      this.error = ''
      // 清空已加载订单ID集合
      this.loadedOrderIds.clear()

      try {
        // 先获取订单总数
        await this.getOrderCount()

        // 再获取所有订单信息
        await this.loadAllOrders()

      } catch (error) {
        console.error('加载订单数据失败:', error)
        this.handleError(error)
      } finally {
        this.loading = false
        this.isDataLoading = false
        console.log('订单数据加载完成')
      }
    },

    // 获取订单总数
    async getOrderCount() {
      try {
        console.log('获取订单总数...')
        const apiClient = authService.getApiClient()
        const response = await apiClient.get('/logistics/orderCount', {
          timeout: 10000
        })

        console.log('订单总数响应:', response.data)

        if (response.data && response.data.code === '0') {
          // 解析复杂的返回数据结构
          const data = response.data.data
          let count = 0

          // 优先从 returnObject 获取
          if (data.returnObject && Array.isArray(data.returnObject) && data.returnObject.length > 0) {
            count = data.returnObject[0]
          }
          // 从 returnABIObject 获取
          else if (data.returnABIObject && Array.isArray(data.returnABIObject) && data.returnABIObject.length > 0) {
            const abiObj = data.returnABIObject[0]
            if (abiObj.numericValue && abiObj.numericValue.value !== undefined) {
              count = abiObj.numericValue.value
            }
          }
          // 从 values 字符串解析
          else if (data.values && typeof data.values === 'string') {
            try {
              // 移除方括号并解析数字
              const valuesStr = data.values.replace(/^\[|\]$/g, '')
              count = parseInt(valuesStr) || 0
            } catch (e) {
              console.warn('解析 values 失败:', e)
            }
          }

          this.orderCount = count
          console.log(`订单总数：${this.orderCount}`)
        } else {
          throw new Error(response.data?.message || '获取订单总数失败')
        }

      } catch (error) {
        console.error('获取订单总数失败:', error)
        throw error
      }
    },

    // 添加图片加载错误处理
    handleImageError(event) {
      console.warn('图片预览加载失败:', event);
    },

    // 加载所有订单
    async loadAllOrders() {
      if (this.orderCount <= 0) {
        this.orders = []
        return
      }

      try {
        console.log(`开始加载 ${this.orderCount} 个订单...`)
        const orderPromises = []

        // 并发请求所有订单详情
        for (let i = 1; i <= this.orderCount; i++) {
          // 防止重复加载同一个订单
          if (!this.loadedOrderIds.has(i)) {
            orderPromises.push(this.getOrderDetail(i))
            this.loadedOrderIds.add(i)
          }
        }

        // 等待所有请求完成
        const orderResults = await Promise.allSettled(orderPromises)

        // 处理结果
        const successfulOrders = []
        orderResults.forEach((result, index) => {
          if (result.status === 'fulfilled' && result.value) {
            const order = result.value

            // 调试信息：打印订单数据
            console.log(`订单 ${order.id} 原始数据:`, {
              sender: order.sender,
              receiver: order.receiver,
              origin: order.origin,
              destination: order.destination,
              driverCount: order.driverCount,
              drivers: order.drivers
            })

            // 关键判断：只保留包含当前司机地址且司机可见状态的订单
            if (this.currentDriverAddress && order.drivers &&
              order.drivers.some(driver =>
                driver.address && driver.address.toLowerCase() === this.currentDriverAddress.toLowerCase()
              ) && this.isDriverVisibleStatus(order.status)) {
              successfulOrders.push(order)
              console.log(`✅ 订单 ${order.id} 包含当前司机地址且状态可见，已添加到列表`)
            } else {
              console.log(`❌ 订单 ${order.id} 不符合条件，已过滤`)
              console.log(`当前司机地址: ${this.currentDriverAddress}`)
              console.log(`订单司机地址:`, order.drivers?.map(d => d.address))
              console.log(`订单状态: ${order.status}, 是否可见: ${this.isDriverVisibleStatus(order.status)}`)
            }
          } else {
            console.warn(`订单 ${index + 1} 加载失败:`, result.reason)
          }
        })

        this.orders = successfulOrders
        console.log(`🎉 成功加载 ${this.orders.length} 个符合条件的订单`)
        console.log('最终显示的订单列表:', this.orders.map(order => ({
          id: order.id,
          sender: order.sender,
          receiver: order.receiver,
          origin: order.origin,
          destination: order.destination,
          driverCount: order.driverCount,
          status: order.status
        })))

      } catch (error) {
        console.error('加载订单列表失败:', error)
        throw error
      }
    },

    // 获取单个订单详情
    async getOrderDetail(orderId) {
      try {
        console.log(`获取订单${orderId}详情`)
        const apiClient = authService.getApiClient()
        const response = await apiClient.get(
          `/logistics/order/${orderId}`,
          {
            timeout: 10000
          }
        )

        console.log(`订单${orderId}响应:`, response.data)

        if (response.data && response.data.code === '0') {
          const orderData = response.data.data

          // 解析订单数据
          const parsedOrder = this.parseOrderData(orderData, orderId)

          // 获取司机信息
          await this.getDriverInfo(parsedOrder)

          return parsedOrder
        } else {
          throw new Error(response.data?.message || `获取订单${orderId}详情失败`)
        }

      } catch (error) {
        console.error(`获取订单${orderId}详情失败:`, error)
        throw error
      }
    },

    // 解析订单数据
    parseOrderData(rawData, orderId) {
      const order = {
        id: orderId,
        sender: '',
        receiver: '',
        origin: '',
        destination: '',
        status: 'unknown',
        shipperAddress: '',
        receiverAddress: '',
        driverCount: 0,
        drivers: [], // 存储司机地址数组
        raw: rawData
      }

      try {
        // 处理新的嵌套数据结构
        this.parseStringInfo(rawData.stringInfo, order);
        this.parseBasicInfo(rawData.basicInfo, order);

        // 处理旧的扁平数据结构（向后兼容）
        if (!rawData.stringInfo && !rawData.basicInfo) {
          // 处理 returnObject 数组格式
          if (rawData.returnObject && Array.isArray(rawData.returnObject)) {
            // 假设格式为 [sender, receiver, origin, destination, status]
            const obj = rawData.returnObject
            order.sender = obj[0] || ''
            order.receiver = obj[1] || ''
            order.origin = obj[2] || ''
            order.destination = obj[3] || ''
            order.status = obj[4] !== undefined ? obj[4] : 'unknown'
          }

          // 处理 returnABIObject 格式（优先级更高）
          if (rawData.returnABIObject && Array.isArray(rawData.returnABIObject)) {
            rawData.returnABIObject.forEach(item => {
              if (item.name) {
                if (item.stringValue) {
                  const value = item.stringValue.value
                  switch (item.name.toLowerCase()) {
                    case 'sender':
                      order.sender = value;
                      break
                    case 'receiver':
                      order.receiver = value;
                      break
                    case 'origin':
                      order.origin = value;
                      break
                    case 'destination':
                      order.destination = value;
                      break
                  }
                } else if (item.numericValue) {
                  const value = item.numericValue.value
                  if (item.name.toLowerCase() === 'status') {
                    order.status = value.toString();
                  }
                } else if (item.addressValue) {
                  const value = item.addressValue.value
                  switch (item.name.toLowerCase()) {
                    case 'shipper':
                      order.shipperAddress = value;
                      break
                    case 'receiver':
                      order.receiverAddress = value;
                      break
                  }
                }
              }
            })
          }

          // 处理 values 字符串格式
          if (rawData.values && typeof rawData.values === 'string') {
            try {
              // 移除首尾的方括号并解析数组
              const valuesStr = rawData.values.replace(/^\[|\]$/g, '')
              const valuesArray = JSON.parse(`[${valuesStr}]`)
              if (Array.isArray(valuesArray)) {
                if (valuesArray.length >= 5) {
                  order.sender = order.sender || valuesArray[0] || ''
                  order.receiver = order.receiver || valuesArray[1] || ''
                  order.origin = order.origin || valuesArray[2] || ''
                  order.destination = order.destination || valuesArray[3] || ''
                  order.status = order.status !== 'unknown' ? order.status : (valuesArray[4] !== undefined ? valuesArray[4].toString() : 'unknown')
                }
              }
            } catch (e) {
              console.warn('解析values字符串失败:', e)
            }
          }
        }

        // 状态映射 - 根据智能合约的状态流转
        const statusMap = {
          '0': 'created',      // 已创建
          '1': 'assigned',     // 已分配
          '2': 'intransit1',   // 第1段运输中
          '3': 'delivered1',   // 第1段已送达
          '4': 'intransit2',   // 第2段运输中
          '5': 'delivered2',   // 第2段已送达
          '6': 'intransit3',   // 第3段运输中
          '7': 'delivered3',   // 第3段已送达
          '8': 'intransit4',   // 第4段运输中
          '9': 'delivered4',   // 第4段已送达
          '10': 'intransit5',  // 第5段运输中
          '11': 'delivered5',  // 第5段已送达
          '12': 'signed',      // 已签收
          '13': 'rejected',    // 已拒签
          // 兼容旧的状态值
          'pending': 'pending',
          'processing': 'processing',
          'completed': 'completed',
          'cancelled': 'cancelled'
        }
        order.status = statusMap[order.status] || order.status

      } catch (error) {
        console.warn(`解析订单${orderId}数据时出错:`, error)
      }

      return order
    },

    // 解析字符串信息部分
    parseStringInfo(stringInfo, order) {
      if (!stringInfo) return;

      // 处理 returnObject 数组
      if (stringInfo.returnObject && Array.isArray(stringInfo.returnObject)) {
        const obj = stringInfo.returnObject;
        order.origin = obj[0] || '';           // fromLocation
        order.destination = obj[1] || '';      // toLocation
        order.sender = obj[2] || '';           // shipperName
        order.receiver = obj[4] || '';         // receiverName
        // obj[3] 是 shipperPhone, obj[5] 是 receiverPhone (暂时不使用)
      }

      // 处理 returnABIObject (优先级更高)
      if (stringInfo.returnABIObject && Array.isArray(stringInfo.returnABIObject)) {
        stringInfo.returnABIObject.forEach(item => {
          if (item.name && item.stringValue) {
            const value = item.stringValue.value;
            switch (item.name) {
              case 'fromLocation':
                order.origin = value;
                break;
              case 'toLocation':
                order.destination = value;
                break;
              case 'shipperName':
                order.sender = value;
                break;
              case 'receiverName':
                order.receiver = value;
                break;
              case 'shipperPhone': /* 可选：存储发货人电话 */
                break;
              case 'receiverPhone': /* 可选：存储收货人电话 */
                break;
            }
          }
        });
      }

      // 处理 values 字符串
      if (stringInfo.values && typeof stringInfo.values === 'string') {
        try {
          const valuesStr = stringInfo.values.replace(/^\[|]$/g, '');
          const valuesArray = JSON.parse(`[${valuesStr}]`);
          if (Array.isArray(valuesArray) && valuesArray.length >= 6) {
            order.origin = order.origin || valuesArray[0] || '';
            order.destination = order.destination || valuesArray[1] || '';
            order.sender = order.sender || valuesArray[2] || '';
            order.receiver = order.receiver || valuesArray[4] || '';
          }
        } catch (e) {
          console.warn('解析stringInfo values失败:', e);
        }
      }
    },

    // 解析基本信息部分
    parseBasicInfo(basicInfo, order) {
      if (!basicInfo) return;

      // 处理 returnObject 数组
      if (basicInfo.returnObject && Array.isArray(basicInfo.returnObject)) {
        const obj = basicInfo.returnObject;
        order.shipperAddress = obj[0] || '';   // shipper address
        order.receiverAddress = obj[1] || '';  // receiver address
        order.status = obj[2] !== undefined ? obj[2].toString() : 'unknown';
        order.driverCount = obj[3] || 0;
      }

      // 处理 returnABIObject (优先级更高)
      if (basicInfo.returnABIObject && Array.isArray(basicInfo.returnABIObject)) {
        basicInfo.returnABIObject.forEach(item => {
          if (item.name) {
            if (item.addressValue) {
              const value = item.addressValue.value;
              switch (item.name) {
                case 'shipper':
                  order.shipperAddress = value;
                  break;
                case 'receiver':
                  order.receiverAddress = value;
                  break;
              }
            } else if (item.numericValue) {
              const value = item.numericValue.value;
              switch (item.name) {
                case 'status':
                  order.status = value.toString();
                  break;
                case 'driverCount':
                  order.driverCount = value;
                  break;
              }
            }
          }
        });
      }

      // 处理 values 字符串
      if (basicInfo.values && typeof basicInfo.values === 'string') {
        try {
          const valuesStr = basicInfo.values.replace(/^\[|]$/g, '');
          const valuesArray = JSON.parse(`[${valuesStr}]`);
          if (Array.isArray(valuesArray) && valuesArray.length >= 4) {
            order.shipperAddress = order.shipperAddress || valuesArray[0] || '';
            order.receiverAddress = order.receiverAddress || valuesArray[1] || '';
            order.status = order.status !== 'unknown' ? order.status : (valuesArray[2] !== undefined ? valuesArray[2].toString() : 'unknown');
            order.driverCount = order.driverCount || valuesArray[3] || 0;
          }
        } catch (e) {
          console.warn('解析basicInfo values失败:', e);
        }
      }
    },

    // 获取司机信息
    async getDriverInfo(order) {
      try {
        console.log(`获取订单${order.id}的司机信息`)

        // 检查是否已经有司机信息，避免重复请求
        if (order.drivers && order.drivers.length > 0) {
          console.log(`订单${order.id}已有司机信息，跳过请求`)
          return
        }

        const apiClient = authService.getApiClient()
        const response = await apiClient.get(
          `/logistics/driverInfos?orderId=${order.id}`,
          {
            timeout: 10000
          }
        )

        console.log(`订单${order.id}司机信息响应:`, response.data)

        if (response.data && response.data.code === '0') {
          const driverData = response.data.data

          // 完全重新初始化司机数组
          order.drivers = []

          // 解析司机数据
          const parsedDrivers = this.parseDriverData(driverData)

          // 确保没有重复的司机信息
          const uniqueDrivers = []
          const seenAddresses = new Set()

          parsedDrivers.forEach(driver => {
            if (!seenAddresses.has(driver.address)) {
              seenAddresses.add(driver.address)
              uniqueDrivers.push(driver)
            }
          })

          order.drivers = uniqueDrivers
          console.log(`订单${order.id}司机信息:`, order.drivers)
        } else {
          console.warn(`获取订单${order.id}司机信息失败:`, response.data?.message)
          order.drivers = []
        }

      } catch (error) {
        console.error(`获取订单${order.id}司机信息失败:`, error)
        order.drivers = []
      }
    },

    // 解析司机数据
    parseDriverData(rawData) {
      const drivers = []
      const processedAddresses = new Set() // 用于去重

      try {
        // 处理 returnObject 数组
        if (rawData.returnObject && Array.isArray(rawData.returnObject)) {
          rawData.returnObject.forEach((address, index) => {
            if (address && address !== '0x0000000000000000000000000000000000000000' &&
              !processedAddresses.has(address)) {
              processedAddresses.add(address)
              drivers.push({
                id: index + 1,
                address: address,
                name: `司机${index + 1}`
              })
            }
          })
        }

        // 处理 returnABIObject (优先级更高)
        if (rawData.returnABIObject && Array.isArray(rawData.returnABIObject)) {
          rawData.returnABIObject.forEach(item => {
            if (item.name && item.addressValue && item.addressValue.value) {
              const address = item.addressValue.value
              if (address && address !== '0x0000000000000000000000000000000000000000' &&
                !processedAddresses.has(address)) {
                processedAddresses.add(address)
                const driverId = parseInt(item.name.replace('driver', '')) || drivers.length + 1
                drivers.push({
                  id: driverId,
                  address: address,
                  name: `司机${driverId}`
                })
              }
            }
          })
        }

        // 处理 values 字符串
        if (rawData.values && typeof rawData.values === 'string') {
          try {
            const valuesStr = rawData.values.replace(/^\[|]$/g, '')
            const valuesArray = JSON.parse(`[${valuesStr}]`)
            if (Array.isArray(valuesArray)) {
              valuesArray.forEach((address, index) => {
                if (address && address !== '0x0000000000000000000000000000000000000000' &&
                  !processedAddresses.has(address)) {
                  processedAddresses.add(address)
                  drivers.push({
                    id: index + 1,
                    address: address,
                    name: `司机${index + 1}`
                  })
                }
              })
            }
          } catch (e) {
            console.warn('解析driver values失败:', e)
          }
        }

      } catch (error) {
        console.warn('解析司机数据时出错:', error)
      }

      return drivers
    },

    // 查看司机详情
    async viewDriverDetails(driver, orderId, segment) {
      this.selectedDriver = driver
      this.driverLoading = true
      this.showDriverModal = true

      try {
        // 从链上获取司机详细信息
        const apiClient = authService.getApiClient()
        const response = await apiClient.get(`/user/info/${driver.address}`, {
          timeout: 15000
        })

        console.log('链上司机信息 API 响应:', response)
        console.log('响应数据:', response.data)

        // 检查响应格式
        if (response.data && response.data.code === '0') {
          // 解析链上返回的用户信息
          const chainUserInfo = this.parseChainUserInfo(response.data.data)

          // 合并链上信息到司机对象
          this.selectedDriver = {
            ...driver,
            chainInfo: chainUserInfo,
            name: chainUserInfo.name || driver.name,
            email: chainUserInfo.email || '',
            role: chainUserInfo.role !== undefined ? chainUserInfo.role : 1,
            roleName: this.getRoleName(chainUserInfo.role !== undefined ? chainUserInfo.role : 1),
            isActive: chainUserInfo.isActive !== undefined ? chainUserInfo.isActive : true
          }
        } else {
          throw new Error(response.data?.message || '获取链上司机信息失败')
        }

        // 获取司机交付信息
        await this.getDeliveryInfo(orderId, segment)

      } catch (error) {
        console.error('获取链上司机信息失败:', error)

        let errorMsg = '获取链上司机信息失败'
        if (error.response) {
          if (error.response.status === 500) {
            errorMsg = '服务器内部错误，请稍后重试'
          } else {
            errorMsg = error.response.data?.message || `HTTP ${error.response.status}: ${error.response.statusText}`
          }
        } else if (error.request) {
          errorMsg = '网络连接失败，请检查网络或服务器状态'
        } else {
          errorMsg = error.message
        }

        // 显示错误但仍然打开模态框显示基础信息
        alert(errorMsg)
      } finally {
        this.driverLoading = false
      }
    },

    async getDeliveryInfo(orderId, segment) {
      try {
        this.deliveryLoading = true
        console.log(`获取订单${orderId}第${segment}段司机交付信息`)

        const apiClient = authService.getApiClient()
        const response = await apiClient.get(
          `/logistics/deliveries?orderId=${orderId}&segment=${segment}`,
          {
            timeout: 10000
          }
        )

        console.log(`订单${orderId}第${segment}段交付信息响应:`, response.data)

        if (response.data && response.data.code === '0') {
          const deliveryData = response.data.data

          // 解析交付数据
          this.deliveryInfo = this.parseDeliveryData(deliveryData)
          console.log(`订单${orderId}第${segment}段交付信息:`, this.deliveryInfo)
        } else {
          console.warn(`获取订单${orderId}第${segment}段交付信息失败:`, response.data?.message)
          this.deliveryInfo = null
        }

      } catch (error) {
        console.error(`获取订单${orderId}第${segment}段交付信息失败:`, error)
        this.deliveryInfo = null
      } finally {
        this.deliveryLoading = false
      }
    },

    // 解析交付数据
    parseDeliveryData(rawData) {
      const delivery = {
        photoHash: '',
        weight: 0,
        timestamp: null,
        formattedTime: ''
      }

      try {
        // 处理 returnObject 数组格式 [photoHash, weight, timestamp]
        if (rawData.returnObject && Array.isArray(rawData.returnObject)) {
          delivery.photoHash = rawData.returnObject[0] || ''
          delivery.weight = rawData.returnObject[1] !== undefined ? rawData.returnObject[1] : 0
          delivery.timestamp = rawData.returnObject[2] !== undefined ? rawData.returnObject[2] : null
        }

        // 处理 returnABIObject 格式（优先级更高）
        if (rawData.returnABIObject && Array.isArray(rawData.returnABIObject)) {
          rawData.returnABIObject.forEach(item => {
            if (item.name) {
              if (item.bytesValue && item.bytesValue.value) {
                if (item.name === 'photoHash') {
                  delivery.photoHash = item.bytesValue.value
                }
              } else if (item.numericValue && item.numericValue.value !== undefined) {
                if (item.name === 'weight') {
                  delivery.weight = item.numericValue.value
                } else if (item.name === 'timestamp') {
                  delivery.timestamp = item.numericValue.value
                }
              }
            }
          })
        }

        // 处理 values 字符串格式
        if (rawData.values && typeof rawData.values === 'string') {
          try {
            const valuesStr = rawData.values.replace(/^\[|]$/g, '')
            const valuesArray = JSON.parse(`[${valuesStr}]`)
            if (Array.isArray(valuesArray) && valuesArray.length >= 3) {
              delivery.photoHash = delivery.photoHash || valuesArray[0] || ''
              delivery.weight = delivery.weight || valuesArray[1] || 0
              delivery.timestamp = delivery.timestamp || valuesArray[2] || null
            }
          } catch (e) {
            console.warn('解析delivery values失败:', e)
          }
        }

        // 格式化时间戳
        if (delivery.timestamp) {
          delivery.formattedTime = this.formatDeliveryTime(delivery.timestamp)
        }

      } catch (error) {
        console.warn('解析交付数据时出错:', error)
      }

      return delivery
    },

    // 格式化交付时间
    formatDeliveryTime(timestamp) {
      if (!timestamp) return '-'
      // 如果时间戳是毫秒格式
      if (timestamp > 1000000000000) {
        return new Date(timestamp).toLocaleString('zh-CN')
      }
      // 如果时间戳是秒格式
      return new Date(timestamp * 1000).toLocaleString('zh-CN')
    },

    // Base64转16进制
    base64ToHex(base64String) {
      if (!base64String) return '-'
      try {
        // 移除可能的前缀（如 "0x"）
        let cleanBase64 = base64String.replace(/^0x/, '')
        // 解码Base64
        const binary = atob(cleanBase64)
        // 转换为16进制
        let hex = ''
        for (let i = 0; i < binary.length; i++) {
          const hexChar = binary.charCodeAt(i).toString(16).padStart(2, '0')
          hex += hexChar
        }
        return hex
      } catch (error) {
        console.warn('Base64转16进制失败:', error)
        return base64String // 如果转换失败，返回原始值
      }
    },

    // 获取货物图片URL
    getPhotoUrl(photoHash) {
      if (!photoHash) return ''
      const hex = this.base64ToHex(photoHash)
      if (hex === '-') return ''
      return `${this.apiBaseUrl}/uploads/images/${hex}.jpg`
    },

    // 解析链上用户信息数据
    parseChainUserInfo(data) {
      if (!data) return {}

      const result = {}

      // 处理 returnObject 数组格式 [name, email, role, isActive]
      if (data.returnObject && Array.isArray(data.returnObject)) {
        result.name = data.returnObject[0] || ''
        result.email = data.returnObject[1] || ''
        result.role = data.returnObject[2] !== undefined ? data.returnObject[2] : null
        result.isActive = data.returnObject[3] !== undefined ? data.returnObject[3] : null
      }

      // 处理 returnABIObject 格式（优先级更高）
      if (data.returnABIObject && Array.isArray(data.returnABIObject)) {
        data.returnABIObject.forEach(item => {
          if (item.name) {
            if (item.stringValue) {
              result[item.name] = item.stringValue.value
            } else if (item.numericValue) {
              result[item.name] = item.numericValue.value
            } else if (item.boolValue) {
              result[item.name] = item.boolValue.value
            } else {
              result[item.name] = item.value !== undefined ? item.value : null
            }
          }
        })
      }

      // 处理 values 字符串格式
      if (data.values && typeof data.values === 'string') {
        try {
          // 移除首尾的方括号并解析数组
          const valuesStr = data.values.replace(/^\[|]$/g, '')
          const valuesArray = JSON.parse(`[${valuesStr}]`)
          if (Array.isArray(valuesArray) && valuesArray.length >= 4) {
            result.name = result.name || valuesArray[0] || ''
            result.email = result.email || valuesArray[1] || ''
            result.role = result.role !== undefined ? result.role : (valuesArray[2] !== undefined ? valuesArray[2] : null)
            result.isActive = result.isActive !== undefined ? result.isActive : (valuesArray[3] !== undefined ? valuesArray[3] : null)
          }
        } catch (e) {
          console.warn('解析values字符串失败:', e)
        }
      }

      return result
    },

    // 获取角色名称
    getRoleName(roleValue) {
      const roleMap = {
        0: '未设置',
        2: '普通用户',
        1: '司机',
        'user': '普通用户',
        'driver': '司机'
      }
      return roleMap[roleValue] || '未知角色'
    },

    // 获取角色标签样式
    getRoleTagClass(role) {
      const classMap = {
        'admin': 'role-tag-admin',
        'driver': 'role-tag-driver',
        'user': 'role-tag-user'
      }
      return classMap[role] || 'role-tag-default'
    },

    // 刷新订单数据
    refreshOrders() {
      // 清除之前的定时器
      if (this.refreshTimeout) {
        clearTimeout(this.refreshTimeout)
      }

      // 设置新的定时器，防抖
      this.refreshTimeout = setTimeout(() => {
        if (!this.loading && !this.isDataLoading) {
          console.log('执行刷新操作')
          this.loadOrderData()
        }
      }, 500) // 500ms防抖延迟
    },

    // 查看订单详情
    viewOrderDetails(order) {
      console.log('查看订单详情:', order.id)
      this.selectedOrder = order
      this.showOrderModal = true
    },

    // 关闭订单详情模态框
    closeOrderModal() {
      this.showOrderModal = false
      this.selectedOrder = null
    },

    // 关闭司机详情模态框
    closeDriverModal() {
      this.showDriverModal = false
      this.selectedDriver = null
      this.deliveryInfo = null
    },

    // 获取订单状态文本 - 根据智能合约状态流转
    getOrderStatusText(status) {
      const statusMap = {
        'created': '已创建',
        'assigned': '已分配',
        'intransit1': '第1段运输中',
        'delivered1': '第1段已送达',
        'intransit2': '第2段运输中',
        'delivered2': '第2段已送达',
        'intransit3': '第3段运输中',
        'delivered3': '第3段已送达',
        'intransit4': '第4段运输中',
        'delivered4': '第4段已送达',
        'intransit5': '第5段运输中',
        'delivered5': '第5段已送达',
        'signed': '已签收',
        'rejected': '已拒签',
        'pending': '待处理',
        'processing': '处理中',
        'completed': '已完成',
        'cancelled': '已取消',
        'unknown': '未知'
      }
      return statusMap[status] || status
    },

    // 获取订单状态标签样式 - 根据智能合约状态流转
    getOrderStatusClass(status) {
      const classMap = {
        'created': 'status-created',
        'assigned': 'status-assigned',
        'intransit1': 'status-intransit',
        'intransit2': 'status-intransit',
        'intransit3': 'status-intransit',
        'intransit4': 'status-intransit',
        'intransit5': 'status-intransit',
        'delivered1': 'status-delivered',
        'delivered2': 'status-delivered',
        'delivered3': 'status-delivered',
        'delivered4': 'status-delivered',
        'delivered5': 'status-delivered',
        'signed': 'status-signed',
        'rejected': 'status-rejected',
        'pending': 'status-pending',
        'processing': 'status-processing',
        'completed': 'status-completed',
        'cancelled': 'status-cancelled',
        'unknown': 'status-unknown'
      }
      return classMap[status] || 'status-default'
    },

    // 格式化时间
    formatTime(timestamp) {
      if (!timestamp) return '-'
      return new Date(timestamp).toLocaleString('zh-CN')
    },

    // 错误处理
    handleError(error) {
      if (error.code === 'ERR_NETWORK' || error.message.includes('ERR_CONNECTION_REFUSED')) {
        this.error = '无法连接到后端服务，请检查后端是否启动并监听在 8080 端口'
      } else if (error.response?.status === 401) {
        this.error = '未授权访问，请重新登录'
        setTimeout(() => {
          this.$router.push('/login')
        }, 3000)
      } else {
        this.error = '操作失败: ' + (error.response?.data?.message || error.message)
      }
    }
  }
}
</script>

<template>
  <div class="driver-history-container">
    <!-- 页面标题 -->
    <div class="page-header">
      <h1>🚗 司机历史订单</h1>
      <p>查看您参与的运输订单历史记录（仅显示运输阶段信息）</p>
    </div>

    <!-- 错误提示 -->
    <div v-if="error" class="error-alert">
      {{ error }}
      <button @click="loadOrderData" class="retry-btn">重试</button>
    </div>

    <!-- 主要内容区域 -->
    <div v-if="loading || isDataLoading" class="loading-state">
      <div class="spinner"></div>
      <p>正在加载订单数据...</p>
    </div>

    <div v-else>
      <!-- 订单列表 -->
      <div class="orders-table-container">
        <table class="orders-table">
          <thead>
          <tr>
            <th>状态</th>
            <th>操作</th>
          </tr>
          </thead>
          <tbody>
          <tr v-for="order in filteredOrders" :key="order.id" class="order-row">
            <td>
                <span :class="['status-tag', getOrderStatusClass(order.status)]">
                  {{ getOrderStatusText(order.status) }}
                </span>
            </td>
            <td class="action-buttons">
              <button
                v-if="canPickupOrder(order)"
                @click="openPickupModal(order)"
                class="btn-pickup"
                title="确认取货"
              >
                确认取货
              </button>
              <button
                v-if="canDeliverOrder(order)"
                @click="openDeliveryModal(order)"
                class="btn-deliver"
                title="确认送达"
              >
                确认送达
              </button>
              <button
                @click="viewOrderDetails(order)"
                class="btn-view"
                title="查看详情"
              >
                查看详情
              </button>
            </td>
          </tr>
          </tbody>
        </table>

        <!-- 空状态 -->
        <div v-if="filteredOrders.length === 0" class="empty-state">
          <div class="empty-icon">📦</div>
          <p>暂无相关订单数据</p>
          <p v-if="!currentDriverAddress" class="warning-text">请确保已正确登录司机账户</p>
          <p v-else class="info-text">注意：根据合约权限，司机只能查看运输阶段及之后的订单信息</p>
        </div>
      </div>
    </div>

    <!-- 确认取货模态框 -->
    <div v-if="showPickupModal" class="modal-overlay" @click="closePickupModal">
      <div class="modal-content" @click.stop>
        <div class="modal-header">
          <h2>确认取货 - 订单 #{{ pickupFormData.orderId }}</h2>
          <button @click="closePickupModal" class="close-btn">×</button>
        </div>
        <div class="modal-body">
          <div class="form-group">
            <label>货物重量 (kg):</label>
            <input
              v-model="pickupFormData.weight"
              type="number"
              step="0.01"
              min="0"
              placeholder="请输入货物重量"
              class="form-input"
            />
          </div>

          <div class="form-group">
            <label>货物图片:</label>
            <input
              type="file"
              accept="image/*"
              @change="handlePhotoUpload($event, 'pickup')"
              class="file-input"
            />
            <div v-if="pickupFormData.photoHash" class="hash-display">
              图片SHA256哈希: {{ pickupFormData.photoHash }}
            </div>
          </div>

          <div class="preview-section" v-if="pickupFormData.cargoImage">
            <h4>图片预览:</h4>
            <img
              v-if="window && window.URL && window.URL.createObjectURL"
              :src="window.URL.createObjectURL(pickupFormData.cargoImage)"
              alt="货物图片预览"
              class="preview-image"
              @error="handleImageError"
            />
            <div v-else class="no-preview">
              浏览器不支持图片预览功能
            </div>
          </div>
        </div>
        <div class="modal-footer">
          <button @click="closePickupModal" class="btn-cancel" :disabled="pickupLoading">
            取消
          </button>
          <button
            @click="confirmPickup"
            class="btn-confirm"
            :disabled="pickupLoading || !pickupFormData.weight || !pickupFormData.cargoImage"
          >
            {{ pickupLoading ? '处理中...' : '确认取货' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 确认送达模态框 -->
    <div v-if="showDeliveryModal" class="modal-overlay" @click="closeDeliveryModal">
      <div class="modal-content" @click.stop>
        <div class="modal-header">
          <h2>确认送达 - 订单 #{{ deliveryFormData.orderId }}</h2>
          <button @click="closeDeliveryModal" class="close-btn">×</button>
        </div>
        <div class="modal-body">
          <p class="delivery-warning">
            确认将货物送达目的地？此操作不可撤销。
          </p>
        </div>
        <div class="modal-footer">
          <button @click="closeDeliveryModal" class="btn-cancel" :disabled="deliveryLoading">
            取消
          </button>
          <button
            @click="confirmDelivery"
            class="btn-confirm"
            :disabled="deliveryLoading"
          >
            {{ deliveryLoading ? '处理中...' : '确认送达' }}
          </button>
        </div>
      </div>
    </div>


    <!-- 订单详情模态框 -->
    <div v-if="showOrderModal" class="modal-overlay" @click="closeOrderModal">
      <div class="modal-content" @click.stop>
        <div class="modal-header">
          <h2>订单详情 #{{ selectedOrder?.id }}</h2>
          <button @click="closeOrderModal" class="close-btn">×</button>
        </div>
        <div class="modal-body" v-if="selectedOrder">
          <div class="order-detail-item">
            <label>订单ID:</label>
            <div class="detail-value">#{{ selectedOrder.id }}</div>
          </div>
          <div class="order-detail-item">
            <label>发货人:</label>
            <div class="detail-value">{{ selectedOrder.sender || '-' }}</div>
          </div>
          <div class="order-detail-item">
            <label>收货人:</label>
            <div class="detail-value">{{ selectedOrder.receiver || '-' }}</div>
          </div>
          <div class="order-detail-item">
            <label>起始地:</label>
            <div class="detail-value">{{ selectedOrder.origin || '-' }}</div>
          </div>
          <div class="order-detail-item">
            <label>目的地:</label>
            <div class="detail-value">{{ selectedOrder.destination || '-' }}</div>
          </div>
          <div class="order-detail-item">
            <label>司机数量:</label>
            <div class="detail-value">
              {{ selectedOrder.driverCount > 0 ? selectedOrder.driverCount : '-' }}
            </div>
          </div>
          <div class="order-detail-item">
            <label>司机信息:</label>
            <div class="detail-value">
              <div v-if="selectedOrder.drivers && selectedOrder.drivers.length > 0" class="drivers-list">
                <div v-for="(driver, index) in selectedOrder.drivers" :key="driver.id" class="driver-item">
                  <span class="driver-name">{{ driver.name }}:</span>
                  <span
                    class="driver-address clickable"
                    @click="viewDriverDetails(driver, selectedOrder.id, index + 1)"
                    title="点击查看司机详情"
                  >
                    {{ driver.address }}
                  </span>
                  <span v-if="driver.address.toLowerCase() === currentDriverAddress.toLowerCase()" class="current-driver-tag">
                    (您)
                  </span>
                </div>
              </div>
              <div v-else>-</div>
            </div>
          </div>
          <div class="order-detail-item">
            <label>发货人地址:</label>
            <div class="detail-value">{{ selectedOrder.shipperAddress || '-' }}</div>
          </div>
          <div class="order-detail-item">
            <label>收货人地址:</label>
            <div class="detail-value">{{ selectedOrder.receiverAddress || '-' }}</div>
          </div>
          <div class="order-detail-item">
            <label>状态:</label>
            <div class="detail-value">
              <span :class="['status-tag', getOrderStatusClass(selectedOrder.status)]">
                {{ getOrderStatusText(selectedOrder.status) }}
              </span>
            </div>
          </div>

          <!-- 原始数据 -->
          <div class="raw-data-section">
            <h3>原始数据</h3>
            <pre class="raw-data">{{ JSON.stringify(selectedOrder.raw, null, 2) }}</pre>
          </div>
        </div>
        <div class="modal-footer">
          <button @click="closeOrderModal" class="btn-cancel">关闭</button>
        </div>
      </div>
    </div>

    <!-- 司机详情模态框 -->
    <div v-if="showDriverModal" class="modal-overlay" @click="closeDriverModal">
      <div class="modal-content" @click.stop>
        <div class="modal-header">
          <h2>司机详情</h2>
          <button @click="closeDriverModal" class="close-btn">×</button>
        </div>
        <div class="modal-body" v-if="selectedDriver">
          <!-- 加载状态 -->
          <div v-if="driverLoading" class="loading-state">
            <div class="spinner"></div>
            <p>正在加载司机信息...</p>
          </div>

          <!-- 司机详细信息 -->
          <div v-else>
            <div class="user-detail-item">
              <label>司机地址:</label>
              <div class="detail-value address-value">{{ selectedDriver.address }}</div>
            </div>
            <div class="user-detail-item">
              <label>姓名:</label>
              <div class="detail-value">
                <span :class="{ 'chain-data': selectedDriver.chainInfo }">
                  {{ selectedDriver.name || '-' }}
                </span>
                <span v-if="selectedDriver.chainInfo" class="chain-badge">链上数据</span>
              </div>
            </div>
            <div class="user-detail-item">
              <label>邮箱:</label>
              <div class="detail-value">
                <span :class="{ 'chain-data': selectedDriver.chainInfo }">
                  {{ selectedDriver.email || '-' }}
                </span>
                <span v-if="selectedDriver.chainInfo" class="chain-badge">链上数据</span>
              </div>
            </div>
            <div class="user-detail-item">
              <label>角色:</label>
              <div class="detail-value">
                <span :class="['role-tag', getRoleTagClass('driver')]">
                  {{ selectedDriver.roleName }}
                </span>
                <span v-if="selectedDriver.chainInfo" class="chain-badge">链上数据</span>
              </div>
            </div>
            <div class="user-detail-item">
              <label>状态:</label>
              <div class="detail-value">
                <span :class="['status-tag', selectedDriver.isActive ? 'status-active' : 'status-inactive']">
                  {{ selectedDriver.isActive ? '活跃' : '非活跃' }}
                </span>
                <span v-if="selectedDriver.chainInfo" class="chain-badge">链上数据</span>
              </div>
            </div>

            <!-- 交付信息 -->
            <div v-if="deliveryInfo" class="delivery-info-section">
              <h3>交付信息</h3>
              <div v-if="deliveryLoading" class="loading-state">
                <div class="spinner"></div>
                <p>正在加载交付信息...</p>
              </div>
              <div v-else>
                <div class="user-detail-item">
                  <label>图片哈希(Base64):</label>
                  <div class="detail-value hash-value">{{ deliveryInfo.photoHash || '-' }}</div>
                </div>
                <div class="user-detail-item">
                  <label>图片哈希(16进制):</label>
                  <div class="detail-value hex-hash-value">{{ base64ToHex(deliveryInfo.photoHash) }}</div>
                </div>
                <div v-if="deliveryInfo.photoHash" class="user-detail-item">
                  <label>货物图片:</label>
                  <img :src="getPhotoUrl(deliveryInfo.photoHash)" alt="货物图片" class="delivery-photo" />
                </div>
                <div class="user-detail-item">
                  <label>重量:</label>
                  <div class="detail-value">{{ deliveryInfo.weight > 0 ? deliveryInfo.weight + ' kg' : '-' }}</div>
                </div>
                <div class="user-detail-item">
                  <label>交付时间:</label>
                  <div class="detail-value">{{ deliveryInfo.formattedTime }}</div>
                </div>
              </div>
            </div>
            <div v-else-if="!deliveryLoading" class="delivery-info-section">
              <h3>交付信息</h3>
              <div class="no-delivery-info">暂无交付信息</div>
            </div>

            <!-- 链上信息详情 -->
            <div v-if="selectedDriver.chainInfo" class="chain-info-section">
              <h3>链上信息详情</h3>
              <div class="user-detail-item">
                <label>链上姓名:</label>
                <div class="detail-value">{{ selectedDriver.chainInfo.name || '-' }}</div>
              </div>
              <div class="user-detail-item">
                <label>链上邮箱:</label>
                <div class="detail-value">{{ selectedDriver.chainInfo.email || '-' }}</div>
              </div>
              <div class="user-detail-item">
                <label>链上角色:</label>
                <div class="detail-value">{{ getRoleName(selectedDriver.chainInfo.role) }}</div>
              </div>
              <div class="user-detail-item">
                <label>链上状态:</label>
                <div class="detail-value">
                  <span :class="['status-tag', selectedDriver.chainInfo.isActive ? 'status-active' : 'status-inactive']">
                    {{ selectedDriver.chainInfo.isActive ? '活跃' : '非活跃' }}
                  </span>
                </div>
              </div>
            </div>
          </div>
        </div>
        <div class="modal-footer">
          <button @click="closeDriverModal" class="btn-cancel">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.driver-history-container {
  padding: 20px;
  background: #f5f7fa;
  min-height: 100vh;
}

.page-header {
  margin-bottom: 30px;
}

.page-header h1 {
  color: #2c3e50;
  margin: 0 0 10px 0;
  font-size: 2rem;
}

.page-header p {
  color: #7f8c8d;
  margin: 0;
  font-size: 1.1rem;
}

.warning-text {
  color: #f39c12;
  font-size: 0.9rem;
  margin-top: 10px;
}

.info-text {
  color: #3498db;
  font-size: 0.9rem;
  margin-top: 10px;
  font-style: italic;
}

.error-alert {
  background: #fee;
  border: 1px solid #fcc;
  color: #c33;
  padding: 15px;
  border-radius: 8px;
  margin-bottom: 20px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.retry-btn {
  background: #c33;
  color: white;
  border: none;
  padding: 8px 16px;
  border-radius: 4px;
  cursor: pointer;
}

.loading-state {
  text-align: center;
  padding: 50px;
  color: #7f8c8d;
}

.spinner {
  width: 40px;
  height: 40px;
  border: 4px solid #f3f3f3;
  border-top: 4px solid #3498db;
  border-radius: 50%;
  animation: spin 1s linear infinite;
  margin: 0 auto 20px;
}

@keyframes spin {
  0% {
    transform: rotate(0deg);
  }
  100% {
    transform: rotate(360deg);
  }
}

.orders-table-container {
  background: white;
  border-radius: 8px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
  overflow: hidden;
}

.orders-table {
  width: 100%;
  border-collapse: collapse;
}

.orders-table th {
  background: #f8f9fa;
  padding: 15px;
  text-align: left;
  font-weight: 600;
  color: #2c3e50;
  border-bottom: 2px solid #eee;
}

.orders-table td {
  padding: 15px;
  border-bottom: 1px solid #eee;
}

.order-row:hover {
  background: #f8f9fa;
}

.status-tag {
  padding: 4px 12px;
  border-radius: 20px;
  font-size: 0.85rem;
  font-weight: 500;
}

.action-buttons {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.btn-pickup {
  padding: 6px 12px;
  background: #f39c12;
  color: white;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 0.9rem;
  font-weight: 500;
}

.btn-pickup:hover {
  background: #e67e22;
}

.btn-deliver {
  padding: 6px 12px;
  background: #27ae60;
  color: white;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 0.9rem;
  font-weight: 500;
}

.btn-deliver:hover {
  background: #219653;
}

.btn-view {
  padding: 6px 12px;
  background: #3498db;
  color: white;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 0.9rem;
  font-weight: 500;
}

.btn-view:hover {
  background: #2980b9;
}

.empty-state {
  text-align: center;
  padding: 60px 20px;
  color: #7f8c8d;
}

.empty-icon {
  font-size: 4rem;
  margin-bottom: 20px;
}

.modal-overlay {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1000;
}

.modal-content {
  background: white;
  border-radius: 12px;
  width: 90%;
  max-width: 600px;
  max-height: 90vh;
  overflow-y: auto;
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 20px;
  border-bottom: 1px solid #eee;
}

.modal-header h2 {
  margin: 0;
  color: #2c3e50;
}

.close-btn {
  background: none;
  border: none;
  font-size: 2rem;
  cursor: pointer;
  color: #aaa;
}

.close-btn:hover {
  color: #2c3e50;
}

.modal-body {
  padding: 20px;
}

.form-group {
  margin-bottom: 20px;
}

.form-group label {
  display: block;
  margin-bottom: 8px;
  font-weight: 600;
  color: #2c3e50;
}

.form-input {
  width: 100%;
  padding: 10px;
  border: 1px solid #ddd;
  border-radius: 4px;
  font-size: 1rem;
}

.file-input {
  width: 100%;
  padding: 10px;
  border: 1px solid #ddd;
  border-radius: 4px;
  background: #f8f9fa;
}

.hash-display {
  margin-top: 10px;
  padding: 10px;
  background: #f8f9fa;
  border-radius: 4px;
  font-family: 'Courier New', monospace;
  font-size: 0.85rem;
  color: #666;
  word-break: break-all;
}

.preview-section {
  margin-top: 20px;
}

.preview-section h4 {
  margin: 0 0 10px 0;
  color: #2c3e50;
}

.preview-image {
  max-width: 100%;
  max-height: 300px;
  border-radius: 8px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.delivery-photo {
  max-width: 100%;
  max-height: 300px;
  border-radius: 8px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
  object-fit: contain;
}

.modal-footer {
  padding: 20px;
  border-top: 1px solid #eee;
  text-align: right;
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.btn-cancel {
  padding: 10px 20px;
  background: #95a5a6;
  color: white;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  font-weight: 500;
}

.btn-cancel:hover:not(:disabled) {
  background: #7f8c8d;
}

.btn-cancel:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.btn-confirm {
  padding: 10px 20px;
  background: #27ae60;
  color: white;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  font-weight: 500;
}

.btn-confirm:hover:not(:disabled) {
  background: #219653;
}

.btn-confirm:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.order-detail-item {
  display: flex;
  margin-bottom: 15px;
}

.order-detail-item label {
  width: 120px;
  font-weight: 600;
  color: #7f8c8d;
}

.detail-value {
  flex: 1;
  color: #2c3e50;
}

.drivers-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.driver-item {
  display: flex;
  align-items: center;
  padding: 8px;
  background: #f8f9fa;
  border-radius: 4px;
}

.driver-name {
  font-weight: 600;
  color: #2c3e50;
  margin-right: 10px;
}

.driver-address {
  font-family: 'Courier New', monospace;
  font-size: 0.9rem;
  color: #3498db;
  cursor: pointer;
}

.driver-address:hover {
  text-decoration: underline;
}

.current-driver-tag {
  margin-left: 8px;
  background: #27ae60;
  color: white;
  padding: 2px 8px;
  border-radius: 12px;
  font-size: 0.8rem;
  font-weight: 500;
}

.clickable {
  cursor: pointer;
}

.clickable:hover {
  text-decoration: underline;
}

.chain-data {
  color: #27ae60;
  font-weight: 500;
}

.chain-badge {
  background: #27ae60;
  color: white;
  padding: 2px 6px;
  border-radius: 12px;
  font-size: 0.7rem;
  margin-left: 8px;
}

.role-tag {
  padding: 4px 10px;
  border-radius: 15px;
  font-size: 0.8rem;
  font-weight: 500;
}


.delivery-info-section {
  margin-top: 20px;
  padding-top: 20px;
  border-top: 1px solid #eee;
}

.chain-info-section {
  margin-top: 20px;
  padding-top: 20px;
  border-top: 1px solid #eee;
}

.delivery-info-section h3,
.chain-info-section h3 {
  margin: 0 0 15px 0;
  color: #2c3e50;
}

.no-delivery-info {
  color: #7f8c8d;
  font-style: italic;
  text-align: center;
  padding: 20px;
}

.user-detail-item {
  display: flex;
  margin-bottom: 15px;
  align-items: flex-start;
}

.user-detail-item label {
  width: 120px;
  font-weight: 600;
  color: #7f8c8d;
  flex-shrink: 0;
}

.address-value {
  font-family: 'Courier New', monospace;
  font-size: 0.9rem;
  word-break: break-all;
}

.hash-value {
  font-family: 'Courier New', monospace;
  font-size: 0.8rem;
  word-break: break-all;
  background: #f8f9fa;
  padding: 8px;
  border-radius: 4px;
}

.hex-hash-value {
  font-family: 'Courier New', monospace;
  font-size: 0.8rem;
  word-break: break-all;
  background: #e8f5e8;
  padding: 8px;
  border-radius: 4px;
  color: #27ae60;
}

.raw-data-section {
  margin-top: 30px;
  padding-top: 20px;
  border-top: 1px solid #eee;
}

.raw-data-section h3 {
  margin: 0 0 15px 0;
  color: #2c3e50;
}

.raw-data {
  background: #f8f9fa;
  padding: 15px;
  border-radius: 4px;
  font-family: 'Courier New', monospace;
  font-size: 0.85rem;
  max-height: 200px;
  overflow-y: auto;
  white-space: pre-wrap;
  word-wrap: break-word;
}
.delivery-warning {
  color: #e74c3c;
  font-weight: 500;
  text-align: center;
  margin: 20px 0;
  padding: 15px;
  background: #fdf2f2;
  border-radius: 4px;
  border-left: 4px solid #e74c3c;
}

</style>

