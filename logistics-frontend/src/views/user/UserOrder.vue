<script>
import axios from 'axios'

export default {
  name: 'UserOrder',
  data() {
    return {
      orders: [],
      loading: false,
      error: '',
      currentUserAddress: '',
      apiBaseUrl: 'http://localhost:8080'
    }
  },
  computed: {
    formattedOrders() {
      return this.orders.map(order => ({
        ...order,
        createTime: this.formatTime(order.createTime),
        updateTime: this.formatTime(order.updateTime),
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
        console.log('=== 开始获取订单 ===')
        console.log('请求地址:', `${this.apiBaseUrl}/logistics/user/${this.currentUserAddress}/orders`)

        const orderListResponse = await axios.get(
          `${this.apiBaseUrl}/logistics/user/${this.currentUserAddress}/orders`,
          {
            headers: {
              'Authorization': `Bearer ${localStorage.getItem('authToken')}`,
              'Content-Type': 'application/json'
            },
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
          console.log('原始orderData:', orderData)
          console.log('userAddress:', orderData.userAddress)
          console.log('orderCount:', orderData.orderCount)
          console.log('orderIds:', orderData.orderIds)
          console.log('rawData:', orderData.rawData)

          // 改进的解析逻辑
          let orderIds = []

          // 优先从rawData解析
          if (orderData.rawData && Array.isArray(orderData.rawData)) {
            if (Array.isArray(orderData.rawData[0])) {
              orderIds = orderData.rawData[0]
              console.log('从rawData[0]解析到订单ID:', orderIds)
            } else {
              orderIds = orderData.rawData
              console.log('从rawData直接解析到订单ID:', orderIds)
            }
          }
          // 备选从orderIds解析
          else if (orderData.orderIds && Array.isArray(orderData.orderIds)) {
            orderIds = orderData.orderIds
            console.log('从orderIds解析到订单ID:', orderIds)
          }

          console.log('最终解析的订单ID列表:', orderIds)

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
        console.log(`获取订单${orderId}详情`)
        const response = await axios.get(
          `${this.apiBaseUrl}/logistics/order/${orderId}`,
          {
            headers: {
              'Authorization': `Bearer ${localStorage.getItem('authToken')}`,
              'Content-Type': 'application/json'
            },
            timeout: 10000
          }
        )

        console.log(`订单${orderId}响应:`, response.data)

        if (response.data && response.data.code === '0') {
          const orderData = response.data.data

          console.log(`订单${orderId}原始数据:`, orderData)

          // 解析订单基本信息
          const basicInfo = this.parseBasicInfo(orderData.basicInfo)
          // 解析订单字符串信息
          const stringInfo = this.parseStringInfo(orderData.stringInfo)

          const result = {
            orderId: orderId,
            ...basicInfo,
            ...stringInfo,
            createTime: Date.now(),
            updateTime: Date.now()
          }

          console.log(`订单${orderId}解析结果:`, result)
          return result
        }
        return null
      } catch (error) {
        console.error(`获取订单${orderId}详情失败:`, error)
        return null
      }
    },

    parseBasicInfo(basicInfo) {
      if (!basicInfo || !basicInfo.returnObject) {
        console.log('basicInfo为空或没有returnObject')
        return {}
      }

      console.log('解析basicInfo:', basicInfo.returnObject)
      const [shipper, receiver, status, driverCount] = basicInfo.returnObject
      return {
        shipperAddress: shipper,
        receiverAddress: receiver,
        status: status,
        driverCount: driverCount
      }
    },

    parseStringInfo(stringInfo) {
      if (!stringInfo || !stringInfo.returnObject) {
        console.log('stringInfo为空或没有returnObject')
        return {}
      }

      console.log('解析stringInfo:', stringInfo.returnObject)
      const [fromLocation, toLocation, shipperName, shipperPhone, receiverName, receiverPhone] = stringInfo.returnObject
      return {
        from: fromLocation,
        to: toLocation,
        senderName: shipperName,
        senderPhone: shipperPhone,
        receiverName: receiverName,
        receiverPhone: receiverPhone
      }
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
        0: '待处理',
        1: '运输中',
        2: '已送达',
        3: '已完成',
        4: '已取消'
      }
      return statusMap[status] || `未知状态(${status})`
    },

    getStatusClass(status) {
      const classMap = {
        0: 'status-pending',
        1: 'status-shipping',
        2: 'status-delivered',
        3: 'status-completed',
        4: 'status-cancelled'
      }
      return classMap[status] || 'status-unknown'
    },

    refreshOrders() {
      console.log('手动刷新订单')
      this.loadUserOrders()
    },

    viewOrderDetail(orderId) {
      console.log('查看订单详情:', orderId)
    }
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
          :key="order.orderId"
          class="order-card"
        >
          <div class="order-header">
            <div class="order-id">
              <span class="label">订单号:</span>
              <span class="value">{{ order.orderId }}</span>
            </div>
            <div class="order-status" :class="getStatusClass(order.status)">
              {{ getOrderStatusText(order.status) }}
            </div>
          </div>

          <div class="order-details">
            <div class="detail-row">
              <span class="label">发货地:</span>
              <span class="value">{{ order.from || '-' }}</span>
            </div>
            <div class="detail-row">
              <span class="label">目的地:</span>
              <span class="value">{{ order.to || '-' }}</span>
            </div>
            <div class="detail-row">
              <span class="label">发货人:</span>
              <span class="value">{{ order.senderName || '-' }}</span>
            </div>
            <div class="detail-row">
              <span class="label">收货人:</span>
              <span class="value">{{ order.receiverName || '-' }}</span>
            </div>
          </div>

          <div class="order-footer">
            <div class="timestamps">
              <div class="time-item">
                <span class="label">创建时间:</span>
                <span class="value">{{ order.createTime }}</span>
              </div>
            </div>
            <button
              @click="viewOrderDetail(order.orderId)"
              class="btn-detail"
            >
              查看详情
            </button>
          </div>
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

.status-pending {
  background: #fff3cd;
  color: #856404;
}

.status-shipping {
  background: #cce5ff;
  color: #004085;
}

.status-delivered {
  background: #d4edda;
  color: #155724;
}

.status-completed {
  background: #d1ecf1;
  color: #0c5460;
}

.status-cancelled {
  background: #f8d7da;
  color: #721c24;
}

.status-unknown {
  background: #e2e3e5;
  color: #383d41;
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
}
</style>
