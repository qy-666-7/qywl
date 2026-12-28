<script>
import authService from '@/services/authService'

export default {
  name: 'AdminOrders',
  data() {
    return {
      orders: [],           // 订单列表
      orderCount: 0,        // 订单总数
      loading: false,       // 加载状态
      error: '',            // 错误信息
      searchKeyword: '',    // 搜索关键词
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
      deliveryLoading: false // 交付信息加载状态
    }
  },
  computed: {
    // 过滤后的订单列表
    filteredOrders() {
      if (!this.searchKeyword) {
        return this.orders
      }
      const keyword = this.searchKeyword.toLowerCase()
      return this.orders.filter(order =>
        order.id.toString().includes(keyword) ||
        (order.sender && order.sender.toLowerCase().includes(keyword)) ||
        (order.receiver && order.receiver.toLowerCase().includes(keyword)) ||
        (order.status && order.status.toLowerCase().includes(keyword))
      )
    },

    // 订单统计信息 - 根据智能合约状态流转重新组织
    orderStats() {
      const stats = {
        total: this.orderCount,
        // 创建和分配阶段
        created: this.orders.filter(order => order.status === 'created').length,
        assigned: this.orders.filter(order => order.status === 'assigned').length,
        // 运输阶段统计
        inTransit: this.orders.filter(order =>
          order.status.startsWith('intransit')
        ).length,
        delivered: this.orders.filter(order =>
          order.status.startsWith('delivered')
        ).length,
        // 最终状态
        signed: this.orders.filter(order => order.status === 'signed').length,
        rejected: this.orders.filter(order => order.status === 'rejected').length,
        // 兼容旧状态
        pending: this.orders.filter(order => order.status === 'pending').length,
        processing: this.orders.filter(order => order.status === 'processing').length,
        completed: this.orders.filter(order => order.status === 'completed').length,
        cancelled: this.orders.filter(order => order.status === 'cancelled').length
      }

      return stats
    }

  },
  mounted() {
    console.log('AdminOrders 组件挂载')
    this.loadOrderData()
  },
  beforeUnmount() {
    // 组件卸载前清理定时器
    if (this.refreshTimeout) {
      clearTimeout(this.refreshTimeout)
    }
  },
  methods: {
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
      // 清空已加载订单 ID 集合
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

        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录')
        }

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
              const valuesStr = data.values.replace(/^\[|]$/g, '')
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
            successfulOrders.push(result.value)
          } else {
            console.warn(`订单 ${index + 1} 加载失败:`, result.reason)
          }
        })

        this.orders = successfulOrders
        console.log(`成功加载 ${this.orders.length} 个订单`)

      } catch (error) {
        console.error('加载订单列表失败:', error)
        throw error
      }
    },

    // 获取单个订单详情
    async getOrderDetail(orderId) {
      try {
        console.log(`获取订单${orderId}详情`)

        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录')
        }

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
              const valuesStr = rawData.values.replace(/^\[|]$/g, '')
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

    async getDriverInfo(order) {
      try {
        console.log(`获取订单${order.id}的司机信息`)

        // 检查是否已经有司机信息，避免重复请求
        if (order.drivers && order.drivers.length > 0) {
          console.log(`订单${order.id}已有司机信息，跳过请求`)
          return
        }

        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录')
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
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录')
        }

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

    // 获取司机交付信息
    async getDeliveryInfo(orderId, segment) {
      try {
        this.deliveryLoading = true
        console.log(`获取订单${orderId}第${segment}段司机交付信息`)

        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录')
        }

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
      }, 500) // 500ms 防抖延迟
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

    // 获取订单状态文本 - 根据智能合约的状态流转
    getOrderStatusText(status) {
      const statusMap = {
        'created': '已创建',
        'assigned': '已分配',
        'intransit1': '第 1 段运输中',
        'delivered1': '第 1 段已送达',
        'intransit2': '第 2 段运输中',
        'delivered2': '第 2 段已送达',
        'intransit3': '第 3 段运输中',
        'delivered3': '第 3 段已送达',
        'intransit4': '第 4 段运输中',
        'delivered4': '第 4 段已送达',
        'intransit5': '第 5 段运输中',
        'delivered5': '第 5 段已送达',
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
        this.error = '操作失败：' + (error.response?.data?.message || error.message)
      }
    }
  }
}
</script>

<template>
  <div class="admin-orders-container">
    <!-- 页面标题 -->
    <div class="page-header">
      <h1>📦 订单管理</h1>
      <p>管理系统所有物流订单，查看订单详情和状态</p>
    </div>

    <!-- 错误提示 -->
    <div v-if="error" class="error-alert">
      {{ error }}
      <button @click="loadOrderData" class="retry-btn">重试</button>
    </div>

    <!-- 统计卡片 - 按照智能合约状态流转重新组织 -->
    <div class="stats-cards">
      <div class="stat-card">
        <div class="stat-number">{{ orderStats.total }}</div>
        <div class="stat-label">总订单数</div>
      </div>
      <div class="stat-card stat-card-created">
        <div class="stat-number">{{ orderStats.created }}</div>
        <div class="stat-label">已创建</div>
      </div>
      <div class="stat-card stat-card-assigned">
        <div class="stat-number">{{ orderStats.assigned }}</div>
        <div class="stat-label">已分配</div>
      </div>
      <div class="stat-card stat-card-intransit">
        <div class="stat-number">{{ orderStats.inTransit }}</div>
        <div class="stat-label">运输中</div>
      </div>
      <div class="stat-card stat-card-delivered">
        <div class="stat-number">{{ orderStats.delivered }}</div>
        <div class="stat-label">已送达</div>
      </div>
      <div class="stat-card stat-card-signed">
        <div class="stat-number">{{ orderStats.signed }}</div>
        <div class="stat-label">已签收</div>
      </div>
      <div class="stat-card stat-card-rejected">
        <div class="stat-number">{{ orderStats.rejected }}</div>
        <div class="stat-label">已拒签</div>
      </div>
    </div>


    <!-- 搜索和操作栏 -->
    <div class="toolbar">
      <div class="search-box">
        <input
          v-model="searchKeyword"
          type="text"
          placeholder="搜索订单ID、发货人、收货人或状态..."
          class="search-input"
        />
        <button @click="refreshOrders" class="refresh-btn" :disabled="loading || isDataLoading">
          {{ (loading || isDataLoading) ? '刷新中...' : '刷新' }}
        </button>
      </div>
    </div>

    <!-- 加载状态 -->
    <div v-if="loading || isDataLoading" class="loading-state">
      <div class="spinner"></div>
      <p>正在加载订单数据...</p>
    </div>

    <!-- 订单列表 -->
    <div v-else class="orders-table-container">
      <table class="orders-table">
        <thead>
        <tr>
          <th>订单ID</th>
          <th>发货人</th>
          <th>收货人</th>
          <th>起始地</th>
          <th>目的地</th>
          <th>状态</th>
          <th>司机数量</th>
          <th>操作</th>
        </tr>
        </thead>
        <tbody>
        <tr v-for="order in filteredOrders" :key="order.id" class="order-row">
          <td>#{{ order.id }}</td>
          <td>{{ order.sender || '-' }}</td>
          <td>{{ order.receiver || '-' }}</td>
          <td>{{ order.origin || '-' }}</td>
          <td>{{ order.destination || '-' }}</td>
          <td>
              <span :class="['status-tag', getOrderStatusClass(order.status)]">
                {{ getOrderStatusText(order.status) }}
              </span>
          </td>
          <td>{{ order.driverCount > 0 ? order.driverCount : '-' }}</td>
          <td>
            <button
              @click="viewOrderDetails(order)"
              class="btn-view"
              title="查看详情"
            >
              查看
            </button>
          </td>
        </tr>
        </tbody>
      </table>

      <!-- 空状态 -->
      <div v-if="filteredOrders.length === 0" class="empty-state">
        <div class="empty-icon">📦</div>
        <p>{{ searchKeyword ? '未找到匹配的订单' : '暂无订单数据' }}</p>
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
.admin-orders-container {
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

.stats-cards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 20px;
  margin-bottom: 30px;
}

.stat-card {
  background: white;
  border-radius: 12px;
  padding: 20px;
  text-align: center;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
  border-left: 4px solid #3498db;
}

.stat-number {
  font-size: 2rem;
  font-weight: bold;
  color: #2c3e50;
  margin-bottom: 5px;
}

.stat-label {
  color: #7f8c8d;
  font-size: 0.9rem;
}

.toolbar {
  background: white;
  padding: 20px;
  border-radius: 8px;
  margin-bottom: 20px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
}

.search-box {
  display: flex;
  gap: 15px;
}

.search-input {
  flex: 1;
  padding: 12px;
  border: 2px solid #ddd;
  border-radius: 6px;
  font-size: 16px;
}

.search-input:focus {
  outline: none;
  border-color: #3498db;
}

.refresh-btn {
  padding: 12px 24px;
  background: #3498db;
  color: white;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  font-weight: 500;
}

.refresh-btn:hover:not(:disabled) {
  background: #2980b9;
}

.refresh-btn:disabled {
  background: #bdc3c7;
  cursor: not-allowed;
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

.order-detail-item {
  display: flex;
  margin-bottom: 15px;
}

.order-detail-item label {
  width: 100px;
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
  min-width: 60px;
}

.driver-address {
  font-family: 'Courier New', monospace;
  font-size: 0.9rem;
  color: #3498db;
  word-break: break-all;
}

/* 司机地址可点击样式 */
.clickable {
  cursor: pointer;
  text-decoration: underline;
}

.clickable:hover {
  color: #2980b9;
  background-color: rgba(52, 152, 219, 0.1);
  border-radius: 4px;
  padding: 2px 4px;
}

.raw-data-section {
  margin-top: 20px;
  padding-top: 20px;
  border-top: 1px solid #eee;
}

.raw-data-section h3 {
  color: #2c3e50;
  margin: 0 0 15px 0;
  font-size: 1.2rem;
}

.raw-data {
  background: #f8f9fa;
  padding: 15px;
  border-radius: 6px;
  font-family: 'Courier New', monospace;
  font-size: 0.9rem;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 200px;
  overflow-y: auto;
}

.modal-footer {
  padding: 20px;
  border-top: 1px solid #eee;
  text-align: right;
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

.btn-cancel:hover {
  background: #7f8c8d;
}

/* 复用AdminUsers中的相关样式 */
.role-tag {
  padding: 4px 12px;
  border-radius: 20px;
  font-size: 0.85rem;
  font-weight: 500;
}

.chain-badge {
  background: #27ae60;
  color: white;
  padding: 2px 8px;
  border-radius: 12px;
  font-size: 0.7rem;
  margin-left: 8px;
  vertical-align: middle;
}

.chain-data {
  font-weight: 500;
  color: #27ae60;
}

.chain-info-section {
  margin-top: 20px;
  padding-top: 20px;
  border-top: 1px solid #eee;
}

.chain-info-section h3 {
  color: #2c3e50;
  margin: 0 0 15px 0;
  font-size: 1.2rem;
}

.chain-info-section .user-detail-item {
  background: #f8f9fa;
  padding: 8px 12px;
  border-radius: 6px;
  margin-bottom: 8px;
}

.chain-info-section .user-detail-item label {
  color: #7f8c8d;
  width: 80px;
}

.user-detail-item {
  display: flex;
  margin-bottom: 15px;
}

.user-detail-item label {
  width: 100px;
  font-weight: 600;
  color: #7f8c8d;
}

.address-value {
  font-family: 'Courier New', monospace;
  font-size: 0.9rem;
  color: #3498db;
  word-break: break-all;
}

.delivery-info-section {
  margin-top: 20px;
  padding-top: 20px;
  border-top: 1px solid #eee;
}

.delivery-info-section h3 {
  color: #2c3e50;
  margin: 0 0 15px 0;
  font-size: 1.2rem;
}

.hash-value {
  font-family: 'Courier New', monospace;
  font-size: 0.8rem;
  color: #3498db;
  word-break: break-all;
  background: #f8f9fa;
  padding: 8px;
  border-radius: 4px;
}

.delivery-photo {
  max-width: 100%;
  max-height: 300px;
  border-radius: 8px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
  object-fit: contain;
}

.no-delivery-info {
  color: #7f8c8d;
  font-style: italic;
  text-align: center;
  padding: 20px;
}

/* 智能合约状态相关样式 */
.stat-card-created {
  border-left-color: #3498db;
}

.stat-card-assigned {
  border-left-color: #9b59b6;
}

.stat-card-intransit {
  border-left-color: #f39c12;
}

.stat-card-delivered {
  border-left-color: #27ae60;
}

.stat-card-signed {
  border-left-color: #1abc9c;
}

.stat-card-rejected {
  border-left-color: #e74c3c;
}

</style>
