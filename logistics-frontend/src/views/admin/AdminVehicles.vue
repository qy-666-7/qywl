<script>
import authService from '@/services/authService'

export default {
  name: 'AdminVehicles',
  data() {
    return {
      // 表单数据
      formData: {
        orderId: '',
        count: 1,
        d1: '',
        d2: '0x0000000000000000000000000000000000000000',
        d3: '0x0000000000000000000000000000000000000000',
        d4: '0x0000000000000000000000000000000000000000',
        d5: '0x0000000000000000000000000000000000000000'
      },

      // 页面状态
      loading: false,
      error: '',
      success: '',

      // 可用司机列表
      availableDrivers: [],
      loadingDrivers: false,

      // API 配置
      apiBaseUrl: 'http://localhost:8080',

      // 表单验证
      formErrors: {},

      // 订单状态预检
      orderStatus: null,
      orderStatusText: '',
      orderStatusChecking: false,
      orderExists: null  // null=未检查, true=存在, false=不存在
    }
  },

  computed: {
    // 司机地址输入框数量
    driverInputs() {
      return Array.from({ length: this.formData.count }, (_, i) => i + 1)
    },

    // 是否表单有效
    isFormValid() {
      return this.formData.orderId &&
        this.formData.count >= 1 &&
        this.formData.count <= 5 &&
        this.validateDriverAddresses()
    }
  },

  mounted() {
    this.loadAvailableDrivers()
    console.log('=== 认证信息检查 ===');
    console.log('用户地址:', localStorage.getItem('userAddress'));
    console.log('私钥:', localStorage.getItem('userPrivateKey'));
    console.log('认证令牌:', localStorage.getItem('authToken'));
  },


  methods: {
    // 加载可用司机列表
    async loadAvailableDrivers() {
      this.loadingDrivers = true
      this.error = ''

      try {
        console.log('获取可用司机列表...')

        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录')
        }

        const apiClient = authService.getApiClient()

        // 使用 apiClient 调用 API
        const response = await apiClient.get('/user/list', {
          timeout: 10000
        })

        console.log('司机列表响应:', response.data)

        if (response.data && response.data.code === '0') {
          // 过滤出司机角色的用户
          const allUsers = response.data.data || []
          this.availableDrivers = allUsers.filter(user => {
            // 根据角色判断是否为司机（role 为 1 或 driver）
            const role = user.role || user.userRole || 0
            return role === 1 || role === 'driver'
          }).map(user => ({
            address: user.address,
            name: user.name || `司机${user.address.substring(0, 6)}`,
            status: user.isActive ? 'available' : 'busy',
            email: user.email || ''
          }))

          console.log('可用司机数量:', this.availableDrivers.length)
        } else {
          throw new Error(response.data?.message || '获取司机列表失败')
        }

      } catch (error) {
        console.error('加载司机列表失败:', error)
        this.error = '加载司机列表失败：' + (error.response?.data?.message || error.message)
        this.availableDrivers = [] // 清空列表
      } finally {
        this.loadingDrivers = false
      }
    },

    // 验证司机地址
    validateDriverAddresses() {
      for (let i = 1; i <= this.formData.count; i++) {
        const driverAddress = this.formData[`d${i}`]
        if (!driverAddress || !this.isValidAddress(driverAddress)) {
          return false
        }
      }
      return true
    },

    // 验证以太坊地址格式
    isValidAddress(address) {
      if (!address) return false
      const addressRegex = /^0x[a-fA-F0-9]{40}$/
      return addressRegex.test(address)
    },

    // 处理司机数量变化
    handleCountChange() {
      // 重置多余的司机地址
      for (let i = this.formData.count + 1; i <= 5; i++) {
        this.formData[`d${i}`] = '0x0000000000000000000000000000000000000000'
      }
    },

    // 选择司机
    selectDriver(index, selectedOption) {
      if (selectedOption && typeof selectedOption === 'object') {
        this.formData[`d${index}`] = selectedOption.address
      }
    },

    // 提交司机分配
    async submitAssignment() {
      console.log('=== 提交司机分配前的认证检查 ===');
      console.log('私钥:', authService.getUserPrivateKey());
      console.log('地址:', authService.getUserAddress());
      console.log('令牌:', authService.getAuthToken());

      // 表单验证
      if (!this.validateForm()) {
        return
      }

      this.loading = true
      this.error = ''
      this.success = ''

      try {
        console.log('提交司机分配请求:', this.formData)

        // 检查私钥认证
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录')
        }

        const apiClient = authService.getApiClient()

        // 使用 apiClient 调用 API
        const response = await apiClient.post(
          '/logistics/assignDrivers',
          this.formData,
          {
            timeout: 15000
          }
        )

        console.log('分配响应:', response.data)

        if (response.data && response.data.code === '0') {
          this.success = '司机分配成功！'
          this.resetForm()
        } else {
          throw new Error(response.data?.message || '分配失败')
        }

      } catch (error) {
        console.error('司机分配失败:', error)
        this.handleError(error)
      } finally {
        this.loading = false
      }
    },

    // 表单验证
    validateForm() {
      this.formErrors = {}

      // 验证订单号
      if (!this.formData.orderId) {
        this.formErrors.orderId = '请输入订单号'
      } else if (this.orderExists === false) {
        this.formErrors.orderId = '该订单号不存在，请输入已创建的订单号'
      } else if (this.orderStatus !== null && this.orderStatus !== 0) {
        this.formErrors.orderId = `订单状态为"${this.orderStatusText}"，只有"已创建"状态的订单才能分配司机`
      }

      // 验证司机数量
      if (this.formData.count < 1 || this.formData.count > 5) {
        this.formErrors.count = '司机数量必须在 1-5 之间'
      }

      // 验证司机地址
      for (let i = 1; i <= this.formData.count; i++) {
        const driverKey = `d${i}`
        const driverAddress = this.formData[driverKey]

        if (!driverAddress) {
          this.formErrors[driverKey] = `请输入第${i}个司机地址`
        } else if (!this.isValidAddress(driverAddress)) {
          this.formErrors[driverKey] = `第${i}个司机地址格式不正确`
        }
      }

      return Object.keys(this.formErrors).length === 0
    },

    // 重置表单
    resetForm() {
      this.formData = {
        orderId: '',
        count: 1,
        d1: '',
        d2: '0x0000000000000000000000000000000000000000',
        d3: '0x0000000000000000000000000000000000000000',
        d4: '0x0000000000000000000000000000000000000000',
        d5: '0x0000000000000000000000000000000000000000'
      }
      this.formErrors = {}
      this.orderStatus = null
      this.orderStatusText = ''
      this.orderExists = null
    },

    // 检查订单状态
    async checkOrderStatus() {
      const orderId = this.formData.orderId
      if (!orderId) {
        this.orderStatus = null
        this.orderStatusText = ''
        this.orderExists = null
        return
      }

      this.orderStatusChecking = true
      this.orderStatus = null
      this.orderStatusText = ''
      this.orderExists = null

      try {
        const apiClient = authService.getApiClient()
        const response = await apiClient.get('/logistics/basicOrders', {
          params: { orderId: orderId },
          timeout: 10000
        })

        if (response.data && response.data.code === '0') {
          const rawData = response.data.data
          let status = null
          if (Array.isArray(rawData)) {
            status = rawData[2]
          } else if (rawData && typeof rawData === 'object') {
            const values = rawData.values || rawData.returnObject
            if (Array.isArray(values)) {
              status = values[2]
            }
          }
          if (status !== null && status !== undefined) {
            this.orderExists = true
            this.orderStatus = Number(status)
            const statusMap = { 0: '已创建', 1: '已分配', 2: '第一段运输中', 3: '第一段已送达',
              4: '第二段运输中', 5: '第二段已送达', 6: '第三段运输中', 7: '第三段已送达',
              8: '第四段运输中', 9: '第四段已送达', 10: '第五段运输中', 11: '第五段已送达',
              12: '已签收', 13: '已拒签' }
            this.orderStatusText = statusMap[this.orderStatus] || `未知(${this.orderStatus})`
          } else {
            this.orderExists = false
            this.orderStatusText = '订单不存在'
          }
        } else {
          this.orderExists = false
          this.orderStatusText = '订单不存在'
        }
      } catch (error) {
        console.warn('检查订单状态失败:', error)
        this.orderExists = false
        this.orderStatusText = '查询失败，请确认订单号是否正确'
      } finally {
        this.orderStatusChecking = false
      }
    },

    // 错误处理
    handleError(error) {
      if (error.code === 'ERR_NETWORK' || error.message.includes('ERR_CONNECTION_REFUSED')) {
        this.error = '无法连接到后端服务，请检查后端是否启动'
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
  <div class="admin-vehicles-container">
    <!-- 页面标题 -->
    <div class="page-header">
      <h1>🚚 司机调度管理</h1>
      <p>为订单分配司机，支持1-5名司机同时调度</p>
    </div>

    <!-- 错误提示 -->
    <div v-if="error" class="error-alert">
      {{ error }}
      <button @click="loadAvailableDrivers" class="retry-btn">重试</button>
    </div>

    <!-- 成功提示 -->
    <div v-if="success" class="success-alert">
      {{ success }}
    </div>

    <!-- 司机分配表单 -->
    <div class="assignment-form-container">
      <div class="form-card">
        <h2>司机分配</h2>

        <form @submit.prevent="submitAssignment" class="assignment-form">
          <!-- 订单号输入 -->
          <div class="form-group">
            <label for="orderId">订单号 *</label>
            <input
              id="orderId"
              v-model="formData.orderId"
              type="number"
              placeholder="请输入订单号"
              class="form-input"
              :class="{ 'error': formErrors.orderId }"
              @blur="checkOrderStatus"
            />
            <div v-if="orderStatusChecking" class="status-checking">
              正在查询订单状态...
            </div>
            <div v-else-if="orderExists === false" class="status-error">
              {{ orderStatusText || '订单不存在' }} ✗
            </div>
            <div v-else-if="orderStatusText && orderStatus === 0" class="status-ok">
              订单状态：{{ orderStatusText }} ✓ 可分配司机
            </div>
            <div v-else-if="orderStatusText && orderStatus !== 0" class="status-warning">
              订单状态：{{ orderStatusText }} ✗ 不可分配司机
            </div>
            <div v-if="formErrors.orderId" class="error-message">
              {{ formErrors.orderId }}
            </div>
          </div>

          <!-- 司机数量选择 -->
          <div class="form-group">
            <label for="count">分配司机数量 *</label>
            <select
              id="count"
              v-model.number="formData.count"
              @change="handleCountChange"
              class="form-select"
              :class="{ 'error': formErrors.count }"
            >
              <option :value="1">1名司机</option>
              <option :value="2">2名司机</option>
              <option :value="3">3名司机</option>
              <option :value="4">4名司机</option>
              <option :value="5">5名司机</option>
            </select>
            <div v-if="formErrors.count" class="error-message">
              {{ formErrors.count }}
            </div>
          </div>

          <!-- 司机地址输入 -->
          <div class="drivers-section">
            <h3>司机地址</h3>

            <div
              v-for="index in driverInputs"
              :key="index"
              class="driver-input-group"
            >
              <div class="driver-input-header">
                <label :for="`d${index}`">司机 {{ index }} *</label>
                <!-- 可用司机选择 -->
                <select
                  v-if="availableDrivers.length > 0"
                  @change="selectDriver(index, $event.target.value ? JSON.parse($event.target.value) : null)"
                  class="driver-selector"
                >
                  <option value="">选择司机...</option>
                  <option
                    v-for="driver in availableDrivers"
                    :key="driver.address"
                    :value="JSON.stringify(driver)"
                    :disabled="driver.status !== 'available'"
                  >
                    {{ driver.name }} ({{ driver.address.substring(0, 10) }}...)
                    <span v-if="driver.status !== 'available'">(忙碌)</span>
                  </option>
                </select>
              </div>

              <input
                :id="`d${index}`"
                v-model="formData[`d${index}`]"
                type="text"
                placeholder="请输入司机以太坊地址"
                class="form-input driver-address-input"
                :class="{ 'error': formErrors[`d${index}`] }"
              />
              <div v-if="formErrors[`d${index}`]" class="error-message">
                {{ formErrors[`d${index}`] }}
              </div>
            </div>
          </div>

          <!-- 提交按钮 -->
          <div class="form-actions">
            <button
              type="submit"
              class="submit-btn"
              :disabled="loading || !isFormValid"
            >
              {{ loading ? '分配中...' : '分配司机' }}
            </button>
            <button
              type="button"
              class="reset-btn"
              @click="resetForm"
              :disabled="loading"
            >
              重置
            </button>
          </div>
        </form>
      </div>
    </div>

    <!-- 可用司机列表 -->
    <div class="drivers-list-container">
      <div class="section-header">
        <h2>可用司机列表</h2>
        <button
          @click="loadAvailableDrivers"
          class="refresh-btn"
          :disabled="loadingDrivers"
        >
          {{ loadingDrivers ? '刷新中...' : '刷新' }}
        </button>
      </div>

      <div v-if="loadingDrivers" class="loading-state">
        <div class="spinner"></div>
        <p>加载司机列表...</p>
      </div>

      <div v-else class="drivers-grid">
        <div
          v-for="driver in availableDrivers"
          :key="driver.address"
          class="driver-card"
          :class="{ 'driver-busy': driver.status !== 'available' }"
        >
          <div class="driver-info">
            <div class="driver-name">{{ driver.name }}</div>
            <div class="driver-address">{{ driver.address }}</div>
            <div class="driver-email" v-if="driver.email">{{ driver.email }}</div>
            <div class="driver-status" :class="driver.status">
              {{ driver.status === 'available' ? '空闲' : '忙碌' }}
            </div>
          </div>
        </div>

        <div v-if="availableDrivers.length === 0" class="empty-drivers">
          <div class="empty-icon">👨‍✈️</div>
          <p v-if="!error">暂无可用司机</p>
          <p v-else>加载司机列表失败</p>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.admin-vehicles-container {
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

.success-alert {
  background: #efe;
  border: 1px solid #cec;
  color: #3a3;
  padding: 15px;
  border-radius: 8px;
  margin-bottom: 20px;
}

.assignment-form-container {
  background: white;
  border-radius: 12px;
  padding: 30px;
  margin-bottom: 30px;
  box-shadow: 0 2px 10px rgba(0,0,0,0.1);
}

.form-card h2 {
  color: #2c3e50;
  margin: 0 0 25px 0;
  font-size: 1.5rem;
  border-bottom: 2px solid #3498db;
  padding-bottom: 10px;
}

.assignment-form {
  max-width: 600px;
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

.form-input, .form-select {
  width: 100%;
  padding: 12px;
  border: 2px solid #ddd;
  border-radius: 6px;
  font-size: 16px;
  transition: border-color 0.3s;
}

.form-input:focus, .form-select:focus {
  outline: none;
  border-color: #3498db;
}

.form-input.error, .form-select.error {
  border-color: #e74c3c;
}

.driver-selector {
  padding: 6px 12px;
  border: 1px solid #ddd;
  border-radius: 4px;
  font-size: 14px;
  margin-left: 10px;
}

.error-message {
  color: #e74c3c;
  font-size: 0.9rem;
  margin-top: 5px;
}

.status-checking {
  color: #856404;
  font-size: 0.85rem;
  margin-top: 5px;
}

.status-ok {
  color: #155724;
  font-size: 0.85rem;
  margin-top: 5px;
  font-weight: 500;
}

.status-warning {
  color: #e74c3c;
  font-size: 0.85rem;
  margin-top: 5px;
  font-weight: 500;
}

.status-error {
  color: #e74c3c;
  font-size: 0.85rem;
  margin-top: 5px;
  font-weight: 600;
}

.drivers-section {
  margin: 30px 0;
}

.drivers-section h3 {
  color: #2c3e50;
  margin: 0 0 20px 0;
  padding-bottom: 10px;
  border-bottom: 1px solid #eee;
}

.driver-input-group {
  margin-bottom: 20px;
}

.driver-input-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}

.driver-input-header label {
  margin: 0;
}

.driver-address-input {
  font-family: 'Courier New', monospace;
  font-size: 14px;
}

.form-actions {
  display: flex;
  gap: 15px;
  margin-top: 30px;
  padding-top: 20px;
  border-top: 1px solid #eee;
}

.submit-btn {
  flex: 1;
  padding: 14px;
  background: #3498db;
  color: white;
  border: none;
  border-radius: 6px;
  font-size: 16px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.3s;
}

.submit-btn:hover:not(:disabled) {
  background: #2980b9;
}

.submit-btn:disabled {
  background: #bdc3c7;
  cursor: not-allowed;
}

.reset-btn {
  padding: 14px 24px;
  background: #95a5a6;
  color: white;
  border: none;
  border-radius: 6px;
  font-size: 16px;
  cursor: pointer;
  transition: background 0.3s;
}

.reset-btn:hover:not(:disabled) {
  background: #7f8c8d;
}

.reset-btn:disabled {
  background: #bdc3c7;
  cursor: not-allowed;
}

.drivers-list-container {
  background: white;
  border-radius: 12px;
  padding: 30px;
  box-shadow: 0 2px 10px rgba(0,0,0,0.1);
}

.section-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 25px;
}

.section-header h2 {
  color: #2c3e50;
  margin: 0;
  font-size: 1.5rem;
}

.refresh-btn {
  padding: 10px 20px;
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
  padding: 40px;
  color: #7f8c8d;
}

.spinner {
  width: 30px;
  height: 30px;
  border: 3px solid #f3f3f3;
  border-top: 3px solid #3498db;
  border-radius: 50%;
  animation: spin 1s linear infinite;
  margin: 0 auto 15px;
}

@keyframes spin {
  0% { transform: rotate(0deg); }
  100% { transform: rotate(360deg); }
}

.drivers-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(250px, 1fr));
  gap: 20px;
}

.driver-card {
  border: 2px solid #ddd;
  border-radius: 8px;
  padding: 20px;
  transition: all 0.3s;
}

.driver-card:hover {
  border-color: #3498db;
  transform: translateY(-2px);
  box-shadow: 0 5px 15px rgba(0,0,0,0.1);
}

.driver-card.driver-busy {
  border-color: #e74c3c;
  opacity: 0.7;
}

.driver-info .driver-name {
  font-size: 1.2rem;
  font-weight: 600;
  color: #2c3e50;
  margin-bottom: 8px;
}

.driver-info .driver-address {
  font-family: 'Courier New', monospace;
  font-size: 0.9rem;
  color: #7f8c8d;
  margin-bottom: 5px;
  word-break: break-all;
}

.driver-info .driver-email {
  font-size: 0.85rem;
  color: #95a5a6;
  margin-bottom: 10px;
}

.driver-status {
  display: inline-block;
  padding: 4px 12px;
  border-radius: 20px;
  font-size: 0.85rem;
  font-weight: 500;
}

.driver-status.available {
  background: #e8f5e8;
  color: #27ae60;
}

.driver-status.busy {
  background: #fceaea;
  color: #e74c3c;
}

.empty-drivers {
  grid-column: 1 / -1;
  text-align: center;
  padding: 60px 20px;
  color: #7f8c8d;
}

.empty-icon {
  font-size: 3rem;
  margin-bottom: 15px;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .admin-vehicles-container {
    padding: 15px;
  }

  .form-actions {
    flex-direction: column;
  }

  .submit-btn {
    width: 100%;
  }

  .driver-input-header {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }

  .driver-selector {
    margin-left: 0;
    width: 100%;
    margin-top: 5px;
  }
}
</style>
