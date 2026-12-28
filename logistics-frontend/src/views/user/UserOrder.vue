<script>
import authService from '@/services/authService'

export default {
  name: 'UserOrder',
  data() {
    return {
      orders: [],
      loading: false,
      error: '',
      currentUserAddress: '',
      apiBaseUrl: 'http://localhost:8080',
      // 添加模态框相关数据
      selectedOrder: null,
      showOrderModal: false,
      selectedDriver: null,
      showDriverModal: false,
      driverLoading: false,
      deliveryInfo: null,
      deliveryLoading: false
    }
  },
  computed: {
    formattedOrders() {
      return this.orders.map(order => ({
        ...order,
        statusText: this.getOrderStatusText(order.status)
      }))
    }
  },
  mounted() {
    this.getCurrentUserAddress()
    this.loadUserOrders()
  },
  methods: {
    getCurrentUserAddress() {
      const user = JSON.parse(localStorage.getItem('userInfo') || '{}')
      this.currentUserAddress = user.address || localStorage.getItem('userAddress') || ''

      console.log('=== 用户信息调试 ===')
      console.log('localStorage userAddress:', localStorage.getItem('userAddress'))
      console.log('localStorage userInfo:', localStorage.getItem('userInfo'))
      console.log('解析后的 currentUserAddress:', this.currentUserAddress)
      console.log('authToken:', localStorage.getItem('authToken'))

      if (!this.currentUserAddress) {
        this.error = '未检测到用户信息，请重新登录'
        setTimeout(() => {
          this.$router.push('/login')
        }, 2000)
      }
    },

    async loadUserOrders() {
      if (!this.currentUserAddress) return

      this.loading = true
      this.error = ''

      try {
        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录');
        }

        // 获取认证信息
        console.log('=== 开始获取订单 ===')

        const apiClient = authService.getApiClient()
        const orderListResponse = await apiClient.get(
          `/logistics/user/${this.currentUserAddress}/orders`,
          {
            timeout: 10000
          }
        )

        console.log('=== 订单列表完整响应 ===')
        console.log('响应状态:', orderListResponse.status)
        console.log('响应头:', orderListResponse.headers)
        console.log('响应数据:', orderListResponse.data)
        console.log('=====================')

        if (orderListResponse.data && orderListResponse.data.code === '0') {
          const orderData = orderListResponse.data.data

          console.log('=== 数据解析详情 ===')
          console.log('原始 orderData:', orderData)
          console.log('userAddress:', orderData.userAddress)
          console.log('orderCount:', orderData.orderCount)
          console.log('orderIds:', orderData.orderIds)
          console.log('rawData:', orderData.rawData)

          // 改进的解析逻辑
          let orderIds = []

          // 优先从 rawData 解析
          if (orderData.rawData && Array.isArray(orderData.rawData)) {
            if (Array.isArray(orderData.rawData[0])) {
              orderIds = orderData.rawData[0]
              console.log('从 rawData[0] 解析到订单 ID:', orderIds)
            } else {
              orderIds = orderData.rawData
              console.log('从 rawData 直接解析到订单 ID:', orderIds)
            }
          }
          // 备选从 orderIds 解析
          else if (orderData.orderIds && Array.isArray(orderData.orderIds)) {
            orderIds = orderData.orderIds
            console.log('从 orderIds 解析到订单 ID:', orderIds)
          }

          console.log('最终解析的订单 ID 列表:', orderIds)

          if (orderIds.length === 0) {
            console.log('未找到订单，显示空状态')
            this.orders = []
            return
          }

          console.log(`开始获取${orderIds.length}个订单的详细信息`)

          // 获取每个订单的详细信息
          const orderDetailsPromises = orderIds.map(orderId =>
            this.getOrderDetail(orderId)
          )

          const orderDetails = await Promise.all(orderDetailsPromises)
          this.orders = orderDetails.filter(order => order !== null)

          console.log(`成功获取到${this.orders.length}个订单`)

        } else {
          throw new Error(orderListResponse.data?.message || '获取订单列表失败')
        }

      } catch (error) {
        console.error('=== 获取订单失败 ===')
        console.error('错误详情:', error)
        console.error('响应数据:', error.response?.data)
        console.error('响应状态:', error.response?.status)
        this.handleError(error)
      } finally {
        this.loading = false
      }
    },

    async getOrderDetail(orderId) {
      try {
        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录');
        }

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

          // 使用与 AdminOrders.vue 相同的解析方法
          const parsedOrder = this.parseOrderData(orderData, orderId)

          // 获取司机信息
          await this.getDriverInfo(parsedOrder)

          return parsedOrder
        }
        return null
      } catch (error) {
        console.error(`获取订单${orderId}详情失败:`, error)
        return null
      }
    },

    // 解析订单数据 - 与AdminOrders.vue保持一致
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
          '0': 'created',
          '1': 'assigned',
          '2': 'intransit1',
          '3': 'delivered1',
          '4': 'intransit2',
          '5': 'delivered2',
          '6': 'intransit3',
          '7': 'delivered3',
          '8': 'intransit4',
          '9': 'delivered4',
          '10': 'intransit5',
          '11': 'delivered5',
          '12': 'signed',
          '13': 'rejected',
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

      if (stringInfo.returnObject && Array.isArray(stringInfo.returnObject)) {
        const obj = stringInfo.returnObject;
        order.origin = obj[0] || '';
        order.destination = obj[1] || '';
        order.sender = obj[2] || '';
        order.receiver = obj[4] || '';
      }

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
            }
          }
        });
      }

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

      if (basicInfo.returnObject && Array.isArray(basicInfo.returnObject)) {
        const obj = basicInfo.returnObject;
        order.shipperAddress = obj[0] || '';
        order.receiverAddress = obj[1] || '';
        order.status = obj[2] !== undefined ? obj[2].toString() : 'unknown';
        order.driverCount = obj[3] || 0;
      }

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
        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录');
        }

        console.log(`获取订单${order.id}的司机信息`)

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
          order.drivers = []
          const parsedDrivers = this.parseDriverData(driverData)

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
      const processedAddresses = new Set()

      try {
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
        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录');
        }

        const apiClient = authService.getApiClient()
        const response = await apiClient.get(`/user/info/${driver.address}`, {

          timeout: 15000
        })

        if (response.data && response.data.code === '0') {
          const chainUserInfo = this.parseChainUserInfo(response.data.data)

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
        alert(errorMsg)
      } finally {
        this.driverLoading = false
      }
    },

    // 获取司机交付信息
    async getDeliveryInfo(orderId, segment) {
      try {
        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录');
        }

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
        if (rawData.returnObject && Array.isArray(rawData.returnObject)) {
          delivery.photoHash = rawData.returnObject[0] || ''
          delivery.weight = rawData.returnObject[1] !== undefined ? rawData.returnObject[1] : 0
          delivery.timestamp = rawData.returnObject[2] !== undefined ? rawData.returnObject[2] : null
        }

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
      if (timestamp > 1000000000000) {
        return new Date(timestamp).toLocaleString('zh-CN')
      }
      return new Date(timestamp * 1000).toLocaleString('zh-CN')
    },

    // Base64转16进制
    base64ToHex(base64String) {
      if (!base64String) return '-'
      try {
        let cleanBase64 = base64String.replace(/^0x/, '')
        const binary = atob(cleanBase64)
        let hex = ''
        for (let i = 0; i < binary.length; i++) {
          const hexChar = binary.charCodeAt(i).toString(16).padStart(2, '0')
          hex += hexChar
        }
        return hex
      } catch (error) {
        console.warn('Base64转16进制失败:', error)
        return base64String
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

      if (data.returnObject && Array.isArray(data.returnObject)) {
        result.name = data.returnObject[0] || ''
        result.email = data.returnObject[1] || ''
        result.role = data.returnObject[2] !== undefined ? data.returnObject[2] : null
        result.isActive = data.returnObject[3] !== undefined ? data.returnObject[3] : null
      }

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

      if (data.values && typeof data.values === 'string') {
        try {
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

    handleError(error) {
      let errorMsg = '获取订单失败'

      if (error.response) {
        switch (error.response.status) {
          case 401:
            errorMsg = '未授权，请重新登录'
            setTimeout(() => {
              this.$router.push('/login')
            }, 2000)
            break
          case 404:
            errorMsg = '未找到订单数据'
            this.orders = []
            break
          case 500:
            errorMsg = '服务器内部错误，请稍后重试'
            break
          default:
            errorMsg = error.response.data?.message || `HTTP ${error.response.status}: ${error.response.statusText}`
        }
      } else if (error.request) {
        errorMsg = '网络连接失败，请检查网络状态'
      } else {
        errorMsg = error.message
      }

      this.error = errorMsg
    },

    formatTime(timestamp) {
      if (!timestamp) return '-'
      const date = new Date(timestamp)
      return date.toLocaleString('zh-CN', {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit'
      })
    },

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

    refreshOrders() {
      console.log('手动刷新订单')
      this.loadUserOrders()
    },

    // 查看订单详情 - 与AdminOrders.vue保持一致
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
    // 判断是否可以确认收货 - 只有在最后一个送达阶段才显示按钮
    canConfirmReceipt(order) {
      // 检查当前用户是否为收货人
      const isReceiver = order.receiverAddress &&
        order.receiverAddress.toLowerCase() === this.currentUserAddress.toLowerCase();

      if (!isReceiver) {
        return false;
      }

      // 根据司机数量确定最后一个送达阶段
      const driverCount = order.driverCount || 1;
      const finalDeliveryStatus = `delivered${driverCount}`;

      // 只有在最后一个送达阶段才显示确认收货按钮
      return order.status === finalDeliveryStatus;
    },

// 确认收货
    async confirmReceipt(order) {
      if (!confirm('确定要确认收货吗？此操作不可撤销。')) {
        return;
      }

      try {
        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录');
        }

        const receiptData = {
          orderId: order.id,
          accept: true
        };

        console.log('发送确认收货请求:', receiptData);

        const apiClient = authService.getApiClient()
        const response = await apiClient.post('/logistics/confirmReceipt', receiptData, {
          timeout: 10000
        });

        if (response.data && response.data.code === '0') {
          alert('确认收货成功！');
          // 刷新订单列表
          this.loadUserOrders();
        } else {
          throw new Error(response.data?.message || '确认收货失败');
        }

      } catch (error) {
        console.error('确认收货失败:', error);
        alert('确认收货失败：' + (error.response?.data?.message || error.message));
      }
    },

// 拒签
    async rejectReceipt(order) {
      if (!confirm('确定要拒签吗？此操作不可撤销。')) {
        return;
      }

      try {
        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录');
        }

        // 使用与确认收货相同的接口，但传入 accept=false
        const rejectData = {
          orderId: order.id,
          accept: false
        };

        console.log('发送拒签请求:', rejectData);

        const apiClient = authService.getApiClient()
        const response = await apiClient.post('/logistics/confirmReceipt', rejectData, {
          timeout: 10000
        });

        if (response.data && response.data.code === '0') {
          alert('拒签成功！');
          // 刷新订单列表
          this.loadUserOrders();
        } else {
          throw new Error(response.data?.message || '拒签失败');
        }

      } catch (error) {
        console.error('拒签失败:', error);
        // 更详细的错误处理
        let errorMsg = '拒签失败';
        if (error.response) {
          if (error.response.data && error.response.data.message) {
            errorMsg = error.response.data.message;
          } else if (error.response.status === 400) {
            errorMsg = '请求参数错误';
          } else if (error.response.status === 401) {
            errorMsg = '未授权，请重新登录';
          } else if (error.response.status === 500) {
            errorMsg = '服务器内部错误';
          } else {
            errorMsg = `HTTP ${error.response.status}: ${error.response.statusText}`;
          }
        } else if (error.request) {
          errorMsg = '网络连接失败，请检查网络状态';
        } else {
          errorMsg = error.message;
        }
        alert('拒签失败：' + errorMsg);
      }
    },


  }
}
</script>

<template>
  <div class="user-orders-container">
    <div class="page-header">
      <div class="header-content">
        <h1>📋 我的订单</h1>
        <p>管理您的所有物流订单</p>
      </div>
      <div class="header-actions">
        <button @click="refreshOrders" class="btn-refresh" :disabled="loading">
          <span v-if="loading">🔄</span>
          <span v-else>🔄</span>
          {{ loading ? '刷新中...' : '刷新' }}
        </button>
        <button @click="$router.push('/user/add')" class="btn-create">
          ➕ 创建订单
        </button>
      </div>
    </div>

    <!-- 错误提示 -->
    <div v-if="error" class="error-message">
      {{ error }}
      <button @click="error = ''" class="close-error">×</button>
    </div>

    <!-- 加载状态 -->
    <div v-if="loading && orders.length === 0" class="loading-state">
      <div class="spinner"></div>
      <p>正在加载订单数据...</p>
    </div>

    <!-- 空状态 -->
    <div v-else-if="!loading && orders.length === 0" class="empty-state">
      <div class="empty-icon">📦</div>
      <h3>暂无订单</h3>
      <p>您还没有创建任何订单</p>
      <button @click="$router.push('/user/add')" class="btn-primary">
        创建第一个订单
      </button>
    </div>

    <!-- 订单列表 -->
    <div v-else class="orders-list">
      <div class="list-header">
        <h2>订单列表 ({{ orders.length }})</h2>
      </div>

      <div class="orders-grid">
        <div
          v-for="order in formattedOrders"
          :key="order.id"
          class="order-card"
        >
          <div class="order-header">
            <div class="order-id">
              <span class="label">订单号:</span>
              <span class="value">#{{ order.id }}</span>
            </div>
            <div class="order-status" :class="getOrderStatusClass(order.status)">
              {{ getOrderStatusText(order.status) }}
            </div>
          </div>

          <div class="order-details">
            <div class="detail-row">
              <span class="label">发货人:</span>
              <span class="value">{{ order.sender || '-' }}</span>
            </div>
            <div class="detail-row">
              <span class="label">收货人:</span>
              <span class="value">{{ order.receiver || '-' }}</span>
            </div>
            <div class="detail-row">
              <span class="label">起始地:</span>
              <span class="value">{{ order.origin || '-' }}</span>
            </div>
            <div class="detail-row">
              <span class="label">目的地:</span>
              <span class="value">{{ order.destination || '-' }}</span>
            </div>
          </div>

          <div class="order-footer">
            <button
              @click="viewOrderDetails(order)"
              class="btn-detail"
            >
              查看详情
            </button>
          </div>
          <!-- 在第1064行左右，查看详情按钮后面添加 -->
          <!-- 确认收货和拒签按钮 -->
          <div v-if="canConfirmReceipt(order)" class="receipt-buttons">
            <button
              @click="confirmReceipt(order)"
              class="btn-confirm-receipt"
              title="确认收货"
            >
              ✅ 确认收货
            </button>
            <button
              @click="rejectReceipt(order)"
              class="btn-reject-receipt"
              title="拒签"
            >
              ❌ 拒签
            </button>
          </div>

        </div>
      </div>
    </div>

    <!-- 订单详情模态框 - 与AdminOrders.vue保持一致 -->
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
              <div v-if="selectedOrder.drivers && selectedOrder.drivers.length > 0"
                   class="drivers-list">
                <div v-for="(driver, index) in selectedOrder.drivers" :key="driver.id"
                     class="driver-item">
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

    <!-- 司机详情模态框 - 与AdminOrders.vue保持一致 -->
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
                <span
                  :class="['status-tag', selectedDriver.isActive ? 'status-active' : 'status-inactive']">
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
                  <div class="detail-value">
                    {{ deliveryInfo.weight > 0 ? deliveryInfo.weight + ' kg' : '-' }}
                  </div>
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
                  <span
                    :class="['status-tag', selectedDriver.chainInfo.isActive ? 'status-active' : 'status-inactive']">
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
.user-orders-container {
  max-width: 1200px;
  margin: 0 auto;
  padding: 20px;
  background: #f5f7fa;
  min-height: 100vh;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 30px;
  flex-wrap: wrap;
  gap: 20px;
}

.header-content h1 {
  color: #2c3e50;
  margin: 0 0 8px 0;
  font-size: 2rem;
}

.header-content p {
  color: #7f8c8d;
  margin: 0;
  font-size: 1.1rem;
}

.header-actions {
  display: flex;
  gap: 15px;
}

.btn-refresh, .btn-create {
  padding: 12px 20px;
  border: none;
  border-radius: 8px;
  font-size: 16px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.3s;
  display: flex;
  align-items: center;
  gap: 8px;
}

.btn-refresh {
  background: #3498db;
  color: white;
}

.btn-refresh:hover:not(:disabled) {
  background: #2980b9;
  transform: translateY(-2px);
}

.btn-refresh:disabled {
  background: #bdc3c7;
  cursor: not-allowed;
  transform: none;
}

.btn-create {
  background: #27ae60;
  color: white;
}

.btn-create:hover {
  background: #229954;
  transform: translateY(-2px);
}

.error-message {
  background: #fee;
  border: 1px solid #fcc;
  color: #c33;
  padding: 15px;
  border-radius: 8px;
  margin-bottom: 20px;
  position: relative;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.close-error {
  background: none;
  border: none;
  font-size: 1.5rem;
  cursor: pointer;
  color: #c33;
}

.loading-state {
  text-align: center;
  padding: 50px;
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

.empty-state {
  text-align: center;
  padding: 60px 20px;
  background: white;
  border-radius: 12px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
}

.empty-icon {
  font-size: 4rem;
  margin-bottom: 20px;
}

.empty-state h3 {
  color: #2c3e50;
  margin: 0 0 10px 0;
}

.empty-state p {
  color: #7f8c8d;
  margin: 0 0 20px 0;
}

.btn-primary {
  background: #3498db;
  color: white;
  border: none;
  padding: 12px 24px;
  border-radius: 6px;
  font-size: 16px;
  cursor: pointer;
  transition: all 0.3s;
}

.btn-primary:hover {
  background: #2980b9;
  transform: translateY(-2px);
}

.list-header {
  margin-bottom: 20px;
}

.list-header h2 {
  color: #2c3e50;
  margin: 0;
  font-size: 1.5rem;
}

.orders-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(350px, 1fr));
  gap: 20px;
}

.order-card {
  background: white;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
  transition: all 0.3s;
  border: 1px solid #eee;
}

.order-card:hover {
  transform: translateY(-5px);
  box-shadow: 0 5px 20px rgba(0, 0, 0, 0.15);
}

.order-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 15px;
  padding-bottom: 15px;
  border-bottom: 1px solid #eee;
}

.order-id .label {
  font-weight: 600;
  color: #2c3e50;
  margin-right: 8px;
}

.order-id .value {
  color: #3498db;
  font-family: monospace;
}

.order-status {
  padding: 6px 12px;
  border-radius: 20px;
  font-size: 14px;
  font-weight: 500;
}

.order-details {
  margin-bottom: 15px;
}

.detail-row {
  display: flex;
  margin-bottom: 8px;
}

.detail-row .label {
  font-weight: 500;
  color: #666;
  width: 80px;
  flex-shrink: 0;
}

.detail-row .value {
  color: #2c3e50;
  flex: 1;
}

.order-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-top: 15px;
  border-top: 1px solid #eee;
}

.timestamps .label {
  font-size: 12px;
  color: #999;
}

.timestamps .value {
  font-size: 12px;
  color: #666;
}

.btn-detail {
  background: #3498db;
  color: white;
  border: none;
  padding: 8px 16px;
  border-radius: 6px;
  font-size: 14px;
  cursor: pointer;
  transition: all 0.3s;
}

.btn-detail:hover {
  background: #2980b9;
}

/* 模态框样式 - 与AdminOrders.vue保持一致 */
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

/* 司机详情模态框相关样式 */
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

.hex-hash-value {
  font-family: 'Courier New', monospace;
  font-size: 0.8rem;
  color: #e74c3c;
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

/* 响应式设计 */
@media (max-width: 768px) {
  .user-orders-container {
    padding: 15px;
  }

  .page-header {
    flex-direction: column;
    align-items: flex-start;
  }

  .header-actions {
    width: 100%;
    justify-content: space-between;
  }

  .orders-grid {
    grid-template-columns: 1fr;
  }

  .order-header {
    flex-direction: column;
    align-items: flex-start;
    gap: 10px;
  }

  .order-footer {
    flex-direction: column;
    gap: 10px;
    align-items: flex-start;
  }

  .modal-content {
    width: 95%;
    margin: 10px;
  }
}
/* 确认收货和拒签按钮样式 */
.receipt-buttons {
  display: flex;
  gap: 10px;
  margin-top: 10px;
}

.btn-confirm-receipt {
  padding: 8px 16px;
  background: #27ae60;
  color: white;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  font-size: 14px;
  font-weight: 500;
  transition: all 0.3s;
}

.btn-confirm-receipt:hover {
  background: #219653;
  transform: translateY(-2px);
}

.btn-reject-receipt {
  padding: 8px 16px;
  background: #e74c3c;
  color: white;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  font-size: 14px;
  font-weight: 500;
  transition: all 0.3s;
}

.btn-reject-receipt:hover {
  background: #c0392b;
  transform: translateY(-2px);
}

/* 响应式设计 */
@media (max-width: 768px) {
  .receipt-buttons {
    flex-direction: column;
    gap: 8px;
  }

  .btn-confirm-receipt,
  .btn-reject-receipt {
    width: 100%;
  }
}

</style>
