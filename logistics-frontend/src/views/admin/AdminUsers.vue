<script>
import authService from '@/services/authService'

export default {
  name: 'AdminUsers',
  data() {
    return {
      users: [],           // 用户列表
      loading: false,      // 加载状态
      error: '',           // 错误信息
      searchKeyword: '',   // 搜索关键词
      selectedUser: null,  // 选中的用户
      showUserModal: false, // 显示用户详情模态框
      apiBaseUrl: 'http://localhost:8080' // API 基础地址
    }
  },
  computed: {
    // 过滤后的用户列表
    filteredUsers() {
      if (!this.searchKeyword) {
        return this.users
      }
      const keyword = this.searchKeyword.toLowerCase()
      return this.users.filter(user =>
        user.address.toLowerCase().includes(keyword) ||
        (user.name && user.name.toLowerCase().includes(keyword)) ||
        (user.email && user.email.toLowerCase().includes(keyword))
      )
    },

    // 用户统计信息
    userStats() {
      return {
        total: this.users.length,
        active: this.users.filter(user => user.isActive).length,
        inactive: this.users.filter(user => !user.isActive).length,
        drivers: this.users.filter(user =>
          user.role === 1 ||
          user.role === 'driver' ||
          user.userRole === 1 ||
          user.userRole === 'driver'
        ).length,
        users: this.users.filter(user =>
          user.role === 2 ||
          user.role === 'user' ||
          user.userRole === 2 ||
          user.userRole === 'user'
        ).length
      }
    }
  },
  mounted() {
    this.loadUsers()
  },
  methods: {
    // 加载用户列表 - 从区块链获取所有信息
    async loadUsers() {
      this.loading = true
      this.error = ''

      try {
        if (!authService.isAuthenticated()) {
          this.error = '请先登录'
          this.$router.push('/login')
          return
        }

        // 使用 authService 的 apiClient
        const apiClient = authService.getApiClient()

        console.log('尝试连接后端 API:', `${this.apiBaseUrl}/user/list`)

        const response = await apiClient.get('/user/list', {
          timeout: 10000
        })

        console.log('API 响应状态:', response.status)
        console.log('API 响应数据:', response.data)

        if (response.data && response.data.data) {
          const responseData = response.data.data

          if (Array.isArray(responseData)) {
            this.users = await Promise.all(
              responseData.map(async (user) => {
                const userAddress = user.address || user.userAddress

                try {
                  const userInfoResp = await apiClient.get(
                    `/user/info/${userAddress}`,
                    {
                      timeout: 5000
                    }
                  )

                  let chainUserInfo = {}
                  if (userInfoResp.data && userInfoResp.data.code === '0') {
                    chainUserInfo = this.parseChainUserInfo(userInfoResp.data.data)
                  }

                  console.log(`用户 ${userAddress} 链上信息:`, chainUserInfo)

                  return {
                    address: userAddress,
                    name: chainUserInfo.name || '',
                    email: chainUserInfo.email || '',
                    role: chainUserInfo.role !== undefined ? chainUserInfo.role : null,
                    roleName: this.getRoleName(chainUserInfo.role !== undefined ? chainUserInfo.role : null),
                    isActive: chainUserInfo.isActive !== undefined ? chainUserInfo.isActive : false
                  }
                } catch (error) {
                  console.warn(`获取用户 ${userAddress} 链上信息失败:`, error)
                  return {
                    address: userAddress,
                    name: '',
                    email: '',
                    role: null,
                    roleName: '未知角色',
                    isActive: false
                  }
                }
              })
            )

            console.log('最终用户列表:', this.users)
          } else {
            this.error = '返回的数据格式不正确'
          }
        } else {
          this.error = '未获取到有效的用户数据'
        }

      } catch (error) {
        console.error('加载用户列表失败:', error)
        console.error('错误详情:', {
          message: error.message,
          code: error.code,
          status: error.response?.status,
          statusText: error.response?.statusText,
          data: error.response?.data
        })

        if (error.code === 'ERR_NETWORK' || error.message.includes('ERR_CONNECTION_REFUSED')) {
          this.error = '无法连接到后端服务，请检查后端是否启动并监听在 8080 端口'
        } else if (error.response?.status === 404) {
          this.error = `API 接口不存在：${this.apiBaseUrl}/user/list`
        } else if (error.response?.status === 401) {
          this.error = '未授权访问，请重新登录'
          setTimeout(() => {
            this.$router.push('/login')
          }, 3000)
        } else {
          this.error = '加载用户列表失败：' + (error.response?.data?.message || error.message)
        }
      } finally {
        this.loading = false
      }
    },


    // 刷新用户列表
    refreshUsers() {
      this.loadUsers()
    },

    // 激活用户
    async activateUser(user) {
      if (!confirm(`确定要激活用户 ${user.name || user.address} 吗？`)) {
        return
      }

      try {
        if (!authService.isAuthenticated()) {
          this.$router.push('/login')
          return
        }

        const apiClient = authService.getApiClient()

        const response = await apiClient.post('/user/activate', {
          "_user": user.address
        }, {
          timeout: 15000
        })

        console.log('激活用户 API 响应:', response)
        console.log('响应数据:', response.data)

        if (response.data && response.data.code === '0') {
          const userIndex = this.users.findIndex(u => u.address === user.address)
          if (userIndex !== -1) {
            this.users[userIndex].isActive = true
          }
          alert('用户激活成功')
        } else {
          const errorMsg = response.data?.message || '激活操作失败'
          throw new Error(errorMsg)
        }

      } catch (error) {
        console.error('激活用户失败:', error)

        let errorMsg = '激活用户失败'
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
      }
    },

    // 停用用户
    async deactivateUser(user) {
      if (!confirm(`确定要停用用户 ${user.name || user.address} 吗？`)) {
        return
      }

      try {
        if (!authService.isAuthenticated()) {
          this.$router.push('/login')
          return
        }

        const apiClient = authService.getApiClient()

        const response = await apiClient.post('/user/deactivate', {
          "_user": user.address
        }, {
          timeout: 15000
        })

        console.log('停用用户 API 响应:', response)
        console.log('响应数据:', response.data)

        if (response.data && response.data.code === '0') {
          const userIndex = this.users.findIndex(u => u.address === user.address)
          if (userIndex !== -1) {
            this.users[userIndex].isActive = false
          }
          alert('用户停用成功')
        } else {
          const errorMsg = response.data?.message || '停用操作失败'
          throw new Error(errorMsg)
        }

      } catch (error) {
        console.error('停用用户失败:', error)

        let errorMsg = '停用用户失败'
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
      }
    },

    // 查看用户详情 - 从链上获取信息
    async viewUserDetails(user) {
      this.selectedUser = user
      this.loading = true

      try {
        if (!authService.isAuthenticated()) {
          this.$router.push('/login')
          return
        }

        const apiClient = authService.getApiClient()

        const response = await apiClient.get(`/user/info/${user.address}`, {
          timeout: 15000
        })

        console.log('链上用户信息 API 响应:', response)
        console.log('响应数据:', response.data)

        if (response.data && response.data.code === '0') {
          const chainUserInfo = this.parseChainUserInfo(response.data.data)

          this.selectedUser = {
            ...user,
            name: chainUserInfo.name || '',
            email: chainUserInfo.email || '',
            role: chainUserInfo.role !== undefined ? chainUserInfo.role : null,
            roleName: this.getRoleName(chainUserInfo.role !== undefined ? chainUserInfo.role : null),
            isActive: chainUserInfo.isActive !== undefined ? chainUserInfo.isActive : false,
            chainInfo: chainUserInfo
          }
        } else {
          throw new Error(response.data?.message || '获取链上用户信息失败')
        }

      } catch (error) {
        console.error('获取链上用户信息失败:', error)

        let errorMsg = '获取链上用户信息失败'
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
        this.loading = false
        this.showUserModal = true
      }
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
          const valuesStr = data.values.replace(/^\[|]$/g, '')
          const valuesArray = JSON.parse(`[${valuesStr}]`)
          if (Array.isArray(valuesArray) && valuesArray.length >= 4) {
            result.name = result.name || valuesArray[0] || ''
            result.email = result.email || valuesArray[1] || ''
            result.role = result.role !== undefined ? result.role : (valuesArray[2] !== undefined ? valuesArray[2] : null)
            result.isActive = result.isActive !== undefined ? result.isActive : (valuesArray[3] !== undefined ? valuesArray[3] : null)
          }
        } catch (e) {
          console.warn('解析 values 字符串失败:', e)
        }
      }

      return result
    },

    // 关闭用户详情模态框
    closeUserModal() {
      this.showUserModal = false
      this.selectedUser = null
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

    // 格式化时间
    formatTime(timestamp) {
      if (!timestamp) return '-'
      return new Date(timestamp).toLocaleString('zh-CN')
    },

    // 获取角色标签样式
    getRoleTagClass(role) {
      const classMap = {
        'admin': 'role-tag-admin',
        'driver': 'role-tag-driver',
        'user': 'role-tag-user'
      }
      return classMap[role] || 'role-tag-default'
    }
  }
}
</script>

<template>
  <div class="admin-users-container">
    <!-- 页面标题 -->
    <div class="page-header">
      <h1>👥 用户管理</h1>
      <p>管理系统所有注册用户，可进行激活/停用操作</p>
    </div>

    <!-- 错误提示 -->
    <div v-if="error" class="error-alert">
      {{ error }}
      <button @click="loadUsers" class="retry-btn">重试</button>
    </div>

    <!-- 统计卡片 -->
    <div class="stats-cards">
      <div class="stat-card">
        <div class="stat-number">{{ userStats.total }}</div>
        <div class="stat-label">总用户数</div>
      </div>
      <div class="stat-card stat-card-success">
        <div class="stat-number">{{ userStats.active }}</div>
        <div class="stat-label">活跃用户</div>
      </div>
      <div class="stat-card stat-card-warning">
        <div class="stat-number">{{ userStats.inactive }}</div>
        <div class="stat-label">非活跃用户</div>
      </div>
      <div class="stat-card stat-card-primary">
        <div class="stat-number">{{ userStats.drivers }}</div>
        <div class="stat-label">司机</div>
      </div>
      <div class="stat-card stat-card-secondary">
        <div class="stat-number">{{ userStats.users }}</div>
        <div class="stat-label">普通用户</div>
      </div>
    </div>

    <!-- 搜索和操作栏 -->
    <div class="toolbar">
      <div class="search-box">
        <input
          v-model="searchKeyword"
          type="text"
          placeholder="搜索用户地址、姓名或邮箱..."
          class="search-input"
        />
        <button @click="refreshUsers" class="refresh-btn" :disabled="loading">
          {{ loading ? '刷新中...' : '刷新' }}
        </button>
      </div>
    </div>

    <!-- 加载状态 -->
    <div v-if="loading" class="loading-state">
      <div class="spinner"></div>
      <p>正在加载用户列表...</p>
    </div>

    <!-- 用户列表 -->
    <div v-else class="users-table-container">
      <table class="users-table">
        <thead>
        <tr>
          <th>用户地址</th>
          <th>姓名</th>
          <th>邮箱</th>
          <th>角色</th>
          <th>状态</th>
          <th>操作</th>
        </tr>
        </thead>
        <tbody>
        <tr v-for="user in filteredUsers" :key="user.address" class="user-row">
          <td>
            <div class="address-cell">
              <span class="address-text">{{ user.address }}</span>
            </div>
          </td>
          <td>{{ user.name || '-' }}</td>
          <td>{{ user.email || '-' }}</td>
          <td>
              <span :class="['role-tag', getRoleTagClass(user.role)]">
                {{ user.roleName }}
              </span>
          </td>
          <td>
              <span :class="['status-tag', user.isActive ? 'status-active' : 'status-inactive']">
                {{ user.isActive ? '活跃' : '非活跃' }}
              </span>
          </td>
          <td>
            <div class="action-buttons">
              <button
                @click="viewUserDetails(user)"
                class="btn-view"
                title="查看详情"
              >
                查看
              </button>
              <button
                v-if="user.isActive"
                @click="deactivateUser(user)"
                class="btn-deactivate"
                title="停用用户"
              >
                停用
              </button>
              <button
                v-else
                @click="activateUser(user)"
                class="btn-activate"
                title="激活用户"
              >
                激活
              </button>
            </div>
          </td>
        </tr>
        </tbody>
      </table>

      <!-- 空状态 -->
      <div v-if="filteredUsers.length === 0" class="empty-state">
        <div class="empty-icon">👥</div>
        <p>{{ searchKeyword ? '未找到匹配的用户' : '暂无用户数据' }}</p>
      </div>
    </div>


    <!-- 用户详情模态框 -->
    <div v-if="showUserModal" class="modal-overlay" @click="closeUserModal">
      <div class="modal-content" @click.stop>
        <div class="modal-header">
          <h2>用户详情</h2>
          <button @click="closeUserModal" class="close-btn">×</button>
        </div>
        <div class="modal-body" v-if="selectedUser">
          <div class="user-detail-item">
            <label>用户地址:</label>
            <div class="detail-value address-value">{{ selectedUser.address }}</div>
          </div>
          <div class="user-detail-item">
            <label>姓名:</label>
            <div class="detail-value">
              <span :class="{ 'chain-data': selectedUser.chainInfo }">
                {{ selectedUser.name || '-' }}
              </span>
              <span v-if="selectedUser.chainInfo" class="chain-badge">链上数据</span>
            </div>
          </div>
          <div class="user-detail-item">
            <label>邮箱:</label>
            <div class="detail-value">
              <span :class="{ 'chain-data': selectedUser.chainInfo }">
                {{ selectedUser.email || '-' }}
              </span>
              <span v-if="selectedUser.chainInfo" class="chain-badge">链上数据</span>
            </div>
          </div>
          <div class="user-detail-item">
            <label>角色:</label>
            <div class="detail-value">
              <span :class="['role-tag', getRoleTagClass(selectedUser.role)]">
                {{ selectedUser.roleName }}
              </span>
              <span v-if="selectedUser.chainInfo" class="chain-badge">链上数据</span>
            </div>
          </div>
          <div class="user-detail-item">
            <label>状态:</label>
            <div class="detail-value">
              <span
                :class="['status-tag', selectedUser.isActive ? 'status-active' : 'status-inactive']">
                {{ selectedUser.isActive ? '活跃' : '非活跃' }}
              </span>
              <span v-if="selectedUser.chainInfo" class="chain-badge">链上数据</span>
            </div>
          </div>
          <div class="user-detail-item">
            <label>注册时间:</label>
            <div class="detail-value">{{ formatTime(selectedUser.createdAt) }}</div>
          </div>
          <!-- 链上信息详情 -->
          <div v-if="selectedUser.chainInfo" class="chain-info-section">
            <h3>链上信息详情</h3>
            <div class="user-detail-item">
              <label>链上姓名:</label>
              <div class="detail-value">{{ selectedUser.chainInfo.name || '-' }}</div>
            </div>
            <div class="user-detail-item">
              <label>链上邮箱:</label>
              <div class="detail-value">{{ selectedUser.chainInfo.email || '-' }}</div>
            </div>
            <div class="user-detail-item">
              <label>链上角色:</label>
              <div class="detail-value">{{ getRoleName(selectedUser.chainInfo.role) }}</div>
            </div>
            <div class="user-detail-item">
              <label>链上状态:</label>
              <div class="detail-value">
                <span
                  :class="['status-tag', selectedUser.chainInfo.isActive ? 'status-active' : 'status-inactive']">
                  {{ selectedUser.chainInfo.isActive ? '活跃' : '非活跃' }}
                </span>
              </div>
            </div>
          </div>
        </div>
        <div class="modal-footer">
          <button @click="closeUserModal" class="btn-cancel">关闭</button>
        </div>
      </div>
    </div>
  </div>

</template>

<style scoped>
.admin-users-container {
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

.stat-card-success {
  border-left-color: #27ae60;
}

.stat-card-warning {
  border-left-color: #f39c12;
}

.stat-card-info {
  border-left-color: #3498db;
}

.stat-card-primary {
  border-left-color: #9b59b6;
}

.stat-card-secondary {
  border-left-color: #7f8c8d;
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

.users-table-container {
  background: white;
  border-radius: 8px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
  overflow: hidden;
}

.users-table {
  width: 100%;
  border-collapse: collapse;
}

.users-table th {
  background: #f8f9fa;
  padding: 15px;
  text-align: left;
  font-weight: 600;
  color: #2c3e50;
  border-bottom: 2px solid #eee;
}

.users-table td {
  padding: 15px;
  border-bottom: 1px solid #eee;
}

.user-row:hover {
  background: #f8f9fa;
}

.address-cell {
  display: flex;
  align-items: center;
}

.address-text {
  font-family: 'Courier New', monospace;
  font-size: 0.9rem;
  color: #3498db;
}

.role-tag {
  padding: 4px 12px;
  border-radius: 20px;
  font-size: 0.85rem;
  font-weight: 500;
}

.status-tag {
  padding: 4px 12px;
  border-radius: 20px;
  font-size: 0.85rem;
  font-weight: 500;
}

.action-buttons {
  display: flex;
  gap: 8px;
}

.btn-view, .btn-activate, .btn-deactivate {
  padding: 6px 12px;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 0.9rem;
  font-weight: 500;
}

.btn-view {
  background: #3498db;
  color: white;
}

.btn-view:hover {
  background: #2980b9;
}

.btn-activate {
  background: #27ae60;
  color: white;
}

.btn-activate:hover {
  background: #219653;
}

.btn-deactivate {
  background: #e74c3c;
  color: white;
}

.btn-deactivate:hover {
  background: #c0392b;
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

.chain-info-section .detail-value {
  color: #2c3e50;
}

.modal-content {
  background: white;
  border-radius: 12px;
  width: 90%;
  max-width: 500px;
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

.user-detail-item {
  display: flex;
  margin-bottom: 15px;
}

.user-detail-item label {
  width: 100px;
  font-weight: 600;
  color: #7f8c8d;
}

.detail-value {
  flex: 1;
  color: #2c3e50;
}

.address-value {
  font-family: 'Courier New', monospace;
  font-size: 0.9rem;
  color: #3498db;
  word-break: break-all;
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
}

.btn-cancel:hover {
  background: #7f8c8d;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .admin-users-container {
    padding: 15px;
  }

  .stats-cards {
    grid-template-columns: repeat(2, 1fr);
  }

  .search-box {
    flex-direction: column;
  }

  .users-table {
    font-size: 0.9rem;
  }

  .users-table th,
  .users-table td {
    padding: 10px 8px;
  }

  .action-buttons {
    flex-direction: column;
  }
}
</style>
