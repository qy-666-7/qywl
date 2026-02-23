<script>
import axios from 'axios'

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
      apiBaseUrl: 'http://localhost:8080' // API 基础地址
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

    // 订单统计信息
    orderStats() {
      return {
        total: this.orderCount,
        pending: this.orders.filter(order => order.status === 'pending').length,
        processing: this.orders.filter(order => order.status === 'processing').length,
        completed: this.orders.filter(order => order.status === 'completed').length,
        cancelled: this.orders.filter(order => order.status === 'cancelled').length
      }
    }
  },
  mounted() {
    this.loadOrderData()
  },
  methods: {
    // 加载订单数据（总数和列表）
    async loadOrderData() {
      this.loading = true
      this.error = ''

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
      }
    },

    // 获取订单总数
    async getOrderCount() {
      try {
        console.log('获取订单总数...')
        const response = await axios.get(`${this.apiBaseUrl}/logistics/orderCount`, {
          headers: {
            'Authorization': `Bearer ${localStorage.getItem('authToken')}`,
            'Content-Type': 'application/json'
          },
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
              console.warn('解析values失败:', e)
            }
          }

          this.orderCount = count
          console.log(`订单总数: ${this.orderCount}`)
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
          orderPromises.push(this.getOrderDetail(i))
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

          // 解析订单数据
          const parsedOrder = this.parseOrderData(orderData, orderId)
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
        weight: 0,
        fee: 0,
        status: 'unknown',
        createTime: null,
        updateTime: null,
        raw: rawData
      }

      try {
        // 处理 returnObject 数组格式
        if (rawData.returnObject && Array.isArray(rawData.returnObject)) {
          // 假设格式为 [sender, receiver, origin, destination, weight, fee, status]
          const obj = rawData.returnObject
          order.sender = obj[0] || ''
          order.receiver = obj[1] || ''
          order.origin = obj[2] || ''
          order.destination = obj[3] || ''
          order.weight = obj[4] !== undefined ? obj[4] : 0
          order.fee = obj[5] !== undefined ? obj[5] : 0
          order.status = obj[6] !== undefined ? obj[6] : 'unknown'
        }

        // 处理 returnABIObject 格式（优先级更高）
        if (rawData.returnABIObject && Array.isArray(rawData.returnABIObject)) {
          rawData.returnABIObject.forEach(item => {
            if (item.name) {
              if (item.stringValue) {
                const value = item.stringValue.value
                switch(item.name.toLowerCase()) {
                  case 'sender': order.sender = value; break
                  case 'receiver': order.receiver = value; break
                  case 'origin': order.origin = value; break
                  case 'destination': order.destination = value; break
                }
              } else if (item.numericValue) {
                const value = item.numericValue.value
                switch(item.name.toLowerCase()) {
                  case 'weight': order.weight = value; break
                  case 'fee': order.fee = value; break
                  case 'status': order.status = value.toString(); break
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
              // 假设格式为 [sender, receiver, origin, destination, weight, fee, status]
              if (valuesArray.length >= 7) {
                order.sender = order.sender || valuesArray[0] || ''
                order.receiver = order.receiver || valuesArray[1] || ''
                order.origin = order.origin || valuesArray[2] || ''
                order.destination = order.destination || valuesArray[3] || ''
                order.weight = order.weight || valuesArray[4] || 0
                order.fee = order.fee || valuesArray[5] || 0
                order.status = order.status !== 'unknown' ? order.status : (valuesArray[6] !== undefined ? valuesArray[6].toString() : 'unknown')
              }
            }
          } catch (e) {
            console.warn('解析values字符串失败:', e)
          }
        }

        // 时间戳处理（如果存在的话）
        if (rawData.timestamp) {
          order.createTime = new Date(rawData.timestamp * 1000)
        }

        if (rawData.updateTime) {
          order.updateTime = new Date(rawData.updateTime * 1000)
        }

        // 状态映射
        const statusMap = {
          '0': 'pending',
          '1': 'processing',
          '2': 'completed',
          '3': 'cancelled',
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

    // 刷新订单数据
    refreshOrders() {
      this.loadOrderData()
    },

    // 查看订单详情
    viewOrderDetails(order) {
      this.selectedOrder = order
      this.showOrderModal = true
    },

    // 关闭订单详情模态框
    closeOrderModal() {
      this.showOrderModal = false
      this.selectedOrder = null
    },

    // 获取订单状态文本
    getOrderStatusText(status) {
      const statusMap = {
        'pending': '待处理',
        'processing': '处理中',
        'completed': '已完成',
        'cancelled': '已取消',
        'unknown': '未知'
      }
      return statusMap[status] || status
    },

    // 获取订单状态标签样式
    getOrderStatusClass(status) {
      const classMap = {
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

    <!-- 统计卡片 -->
    <div class="stats-cards">
      <div class="stat-card">
        <div class="stat-number">{{ orderStats.total }}</div>
        <div class="stat-label">总订单数</div>
      </div>
      <div class="stat-card stat-card-warning">
        <div class="stat-number">{{ orderStats.pending }}</div>
        <div class="stat-label">待处理</div>
      </div>
      <div class="stat-card stat-card-info">
        <div class="stat-number">{{ orderStats.processing }}</div>
        <div class="stat-label">处理中</div>
      </div>
      <div class="stat-card stat-card-success">
        <div class="stat-number">{{ orderStats.completed }}</div>
        <div class="stat-label">已完成</div>
      </div>
      <div class="stat-card stat-card-danger">
        <div class="stat-number">{{ orderStats.cancelled }}</div>
        <div class="stat-label">已取消</div>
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
        <button @click="refreshOrders" class="refresh-btn" :disabled="loading">
          {{ loading ? '刷新中...' : '刷新' }}
        </button>
      </div>
    </div>

    <!-- 加载状态 -->
    <div v-if="loading" class="loading-state">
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
          <th>重量(kg)</th>
          <th>费用</th>
          <th>状态</th>
          <th>创建时间</th>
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
          <td>{{ order.weight > 0 ? order.weight : '-' }}</td>
          <td>{{ order.fee > 0 ? order.fee + ' ETH' : '-' }}</td>
          <td>
              <span :class="['status-tag', getOrderStatusClass(order.status)]">
                {{ getOrderStatusText(order.status) }}
              </span>
          </td>
          <td>{{ formatTime(order.createTime) }}</td>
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
            <label>重量:</label>
            <div class="detail-value">{{ selectedOrder.weight > 0 ? selectedOrder.weight + ' kg' : '-' }}</div>
          </div>
          <div class="order-detail-item">
            <label>费用:</label>
            <div class="detail-value">{{ selectedOrder.fee > 0 ? selectedOrder.fee + ' ETH' : '-' }}</div>
          </div>
          <div class="order-detail-item">
            <label>状态:</label>
            <div class="detail-value">
              <span :class="['status-tag', getOrderStatusClass(selectedOrder.status)]">
                {{ getOrderStatusText(selectedOrder.status) }}
              </span>
            </div>
          </div>
          <div class="order-detail-item">
            <label>创建时间:</label>
            <div class="detail-value">{{ formatTime(selectedOrder.createTime) }}</div>
          </div>
          <div class="order-detail-item">
            <label>更新时间:</label>
            <div class="detail-value">{{ formatTime(selectedOrder.updateTime) }}</div>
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
  box-shadow: 0 2px 10px rgba(0,0,0,0.1);
  border-left: 4px solid #3498db;
}

.stat-card-warning {
  border-left-color: #f39c12;
}

.stat-card-info {
  border-left-color: #3498db;
}

.stat-card-success {
  border-left-color: #27ae60;
}

.stat-card-danger {
  border-left-color: #e74c3c;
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
  box-shadow: 0 2px 10px rgba(0,0,0,0.1);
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
  0% { transform: rotate(0deg); }
  100% { transform: rotate(360deg); }
}

.orders-table-container {
  background: white;
  border-radius: 8px;
  box-shadow: 0 2px 10px rgba(0,0,0,0.1);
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

.status-pending {
  background: #fef9e7;
  color: #f39c12;
  border: 1px solid #f39c12;
}

.status-processing {
  background: #e3f2fd;
  color: #3498db;
  border: 1px solid #3498db;
}

.status-completed {
  background: #e8f5e8;
  color: #27ae60;
  border: 1px solid #27ae60;
}

.status-cancelled {
  background: #fceaea;
  color: #e74c3c;
  border: 1px solid #e74c3c;
}

.status-unknown {
  background: #f8f9fa;
  color: #7f8c8d;
  border: 1px solid #7f8c8d;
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
  background: rgba(0,0,0,0.5);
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
</style>
