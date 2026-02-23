<script>
export default {
  name: 'AdminDashboard',
  data() {
    return {
      userRole: '', // 用户角色：admin(老板)、driver(司机)、user(普通用户)
      userInfo: null,
      loading: true,
      error: ''
    }
  },
  computed: {
    // 根据角色显示不同的面板
    dashboardPanels() {
      const panels = {
        admin: [
          {
            title: '系统概览',
            icon: '📊',
            content: '查看系统整体运营数据',
            route: '/admin/overview'
          },
          {
            title: '订单管理',
            icon: '📋',
            content: '管理所有订单信息',
            route: '/admin/orders'
          },
          {
            title: '用户管理',
            icon: '👥',
            content: '管理系统用户权限',
            route: '/admin/users'
          },
          {
            title: '车辆调度',
            icon: '🚚',
            content: '车辆资源分配与调度',
            route: '/admin/vehicles'
          }
        ],
        driver: [
          {
            title: '待处理任务',
            icon: '⏳',
            content: '查看当前待执行的运输任务',
            route: '/driver/pending'
          },
          {
            title: '运输记录',
            icon: '🛣️',
            content: '查看历史运输任务记录',
            route: '/driver/history'
          },
          {
            title: '车辆状态',
            icon: '🚛',
            content: '查看当前车辆运行状态',
            route: '/driver/vehicle/status'
          }
        ],
        user: [
          {
            title: '个人订单',
            icon: '📦',
            content: '查看我的所有订单',
            route: '/user/orders'
          },
          {
            title: '收货确认',
            icon: '✅',
            content: '确认货物已收到',
            route: '/user/receipt'
          },
          {
            title: '订单跟踪',
            icon: '📍',
            content: '实时跟踪订单状态',
            route: '/user/tracking'
          },
          {
            title: '创建订单',
            icon: '🏠',
            content: '创建新订单',
            route: '/user/add'
          }
        ]
      }
      return panels[this.userRole] || []
    }
  },
  mounted() {
    this.initializeDashboard()
  },
  methods: {
    // 初始化仪表板
    async initializeDashboard() {
      this.loading = true
      this.error = ''

      try {
        // 从本地存储获取用户信息
        const userAddress = localStorage.getItem('userAddress')
        const authToken = localStorage.getItem('authToken')

        console.log('获取到的用户信息:', { userAddress, authToken })

        if (!userAddress || !authToken) {
          console.log('未找到用户信息，跳转到登录页')
          this.$router.push('/login')
          return
        }

        // 获取用户角色信息
        await this.getUserRole(userAddress)

      } catch (error) {
        console.error('初始化仪表板失败:', error)
        this.error = '加载仪表板失败: ' + error.message
        // 3秒后跳转到登录页
        setTimeout(() => {
          this.$router.push('/login')
        }, 3000)
      } finally {
        this.loading = false
      }
    },

    // ... existing code ...
    // 获取用户角色 - 从链上获取信息
    async getUserRole(userAddress) {
      try {
        console.log('开始从链上获取用户角色，地址:', userAddress)

        // 调用链上用户信息API
        const response = await fetch(`http://localhost:8080/user/info/${userAddress}`, {
          method: 'GET',
          headers: {
            'Content-Type': 'application/json',
            'Authorization': `Bearer ${localStorage.getItem('authToken')}`
          }
        })

        if (response.ok) {
          const result = await response.json()
          console.log('链上API响应:', result)

          // 检查响应格式
          if (result && result.code === '0' && result.data) {
            // 解析链上返回的用户信息
            const chainUserInfo = this.parseChainUserInfo(result.data)
            console.log('解析后的链上用户信息:', chainUserInfo)

            // 确保角色值正确映射
            const rawRole = chainUserInfo.role !== undefined ? chainUserInfo.role : 1
            this.userRole = this.mapRoleValue(rawRole)
            this.userInfo = {
              address: userAddress,
              role: this.userRole,
              name: chainUserInfo.name || '未知用户',
              email: chainUserInfo.email,
              isActive: chainUserInfo.isActive,
              rawRole: rawRole // 保留原始角色值用于调试
            }

            console.log('从链上设置用户信息成功:', this.userInfo)
            console.log('用户角色:', this.userRole)
            return
          } else {
            throw new Error(result?.message || '链上API返回格式错误')
          }
        } else {
          throw new Error(`链上API调用失败，状态码: ${response.status}`)
        }

      } catch (error) {
        console.error('从链上获取用户角色失败:', error)

        // 降级到默认用户角色
        console.log('使用默认用户角色')
        this.userRole = 'user'
        this.userInfo = {
          address: userAddress,
          role: 'user',
          name: '用户'
        }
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
        console.log('从returnObject解析:', result)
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
        console.log('从returnABIObject解析:', result)
      }

      // 处理 values 字符串格式
      if (data.values && typeof data.values === 'string') {
        try {
          // 移除首尾的方括号并解析数组
          const valuesStr = data.values.replace(/^\[|\]$/g, '')
          const valuesArray = JSON.parse(`[${valuesStr}]`)
          if (Array.isArray(valuesArray) && valuesArray.length >= 4) {
            result.name = result.name || valuesArray[0] || ''
            result.email = result.email || valuesArray[1] || ''
            result.role = result.role !== undefined ? result.role : (valuesArray[2] !== undefined ? valuesArray[2] : null)
            result.isActive = result.isActive !== undefined ? result.isActive : (valuesArray[3] !== undefined ? valuesArray[3] : null)
          }
          console.log('从values字符串解析:', result)
        } catch (e) {
          console.warn('解析values字符串失败:', e)
        }
      }

      return result
    },

    // 映射角色数值到角色名称
    mapRoleValue(roleValue) {
      console.log('映射角色值:', roleValue, '类型:', typeof roleValue)

      const roleMapping = {
        0:'admin',
        2: 'user',
        1: 'driver',
        'boss': 'admin',
        '普通用户': 'user',
        '司机': 'driver',
        'BOSS': 'admin',
        'user': 'user',
        'driver': 'driver',
      }

      const mappedRole = roleMapping[roleValue] || 'user'
      console.log('映射结果:', mappedRole)
      return mappedRole
    },
// ... existing code ...


    // ... existing code ...
    // 处理面板点击事件
    handlePanelClick(panel) {
      console.log('点击面板:', panel.title, '路由:', panel.route)

      // 检查是否为已实现的功能页面
      const implementedRoutes = [
        '/admin/users',
        '/admin/orders',
        '/admin/vehicles',
        '/user/add',
        '/user/receipt',
        '/user/tracking'
      ]

      if (implementedRoutes.includes(panel.route)) {
        // 直接跳转到已实现的页面
        this.$router.push(panel.route)
        return
      }

      // 其他面板显示开发中提示
      alert(`即将跳转到: ${panel.title}\n功能开发中...`)
    },
// ... existing code ...


    // 退出登录
    handleLogout() {
      console.log('用户退出登录')
      localStorage.removeItem('userAddress')
      localStorage.removeItem('authToken')
      this.$router.push('/login')
    }
  }
}
</script>

<template>
  <div class="dashboard-container">
    <!-- 错误提示 -->
    <div v-if="error" class="error-message">
      {{ error }}
    </div>

    <!-- 加载状态 -->
    <div v-if="loading" class="loading">
      <div class="spinner"></div>
      <p>正在加载仪表板...</p>
      <p class="loading-address" v-if="userInfo">
        地址: {{ userInfo?.address?.substring(0, 15) }}...
      </p>
    </div>

    <!-- 仪表板内容 -->
    <div v-else class="dashboard-content">
      <!-- 头部信息 -->
      <div class="dashboard-header">
        <h1>
          <span v-if="userRole === 'admin'">👑 老板</span>
          <span v-else-if="userRole === 'driver'">🚗 司机</span>
          <span v-else>👤 用户</span>
          仪表板
        </h1>
        <div class="user-info">
          <span>欢迎, {{ userInfo?.name || '用户' }}</span>
          <span class="user-address">地址: {{ userInfo?.address?.substring(0, 10) }}...</span>
          <button @click="handleLogout" class="logout-btn">退出</button>
        </div>
      </div>

      <!-- 功能面板网格 -->
      <div class="panels-grid">
        <div
          v-for="(panel, index) in dashboardPanels"
          :key="index"
          class="panel-card"
          @click="handlePanelClick(panel)"
        >
          <div class="panel-icon">{{ panel.icon }}</div>
          <h3 class="panel-title">{{ panel.title }}</h3>
          <p class="panel-content">{{ panel.content }}</p>
          <div class="panel-arrow">→</div>
        </div>
      </div>

      <!-- 角色提示 -->
      <div class="role-hint">
        <p>
          当前身份：
          <strong v-if="userRole === 'admin'" class="role-admin">老板</strong>
          <strong v-else-if="userRole === 'driver'" class="role-driver">司机</strong>
          <strong v-else class="role-user">普通用户</strong>
        </p>
        <p class="debug-info" v-if="userInfo">
          调试信息：角色={{ userRole }} | 地址={{ userInfo.address }}
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.dashboard-container {
  min-height: 100vh;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  padding: 20px;
}

.error-message {
  color: #721c24;
  background-color: #f8d7da;
  border: 1px solid #f5c6cb;
  padding: 15px;
  border-radius: 8px;
  margin: 20px auto;
  max-width: 800px;
  text-align: center;
}

.loading {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 80vh;
  color: white;
}

.spinner {
  width: 50px;
  height: 50px;
  border: 5px solid rgba(255, 255, 255, 0.3);
  border-radius: 50%;
  border-top-color: white;
  animation: spin 1s ease-in-out infinite;
  margin-bottom: 20px;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.loading-address {
  font-family: 'Courier New', monospace;
  font-size: 0.9rem;
  opacity: 0.8;
}

.dashboard-content {
  max-width: 1200px;
  margin: 0 auto;
}

.dashboard-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 30px;
  padding: 25px;
  background: rgba(255, 255, 255, 0.15);
  border-radius: 15px;
  backdrop-filter: blur(10px);
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.1);
}

.dashboard-header h1 {
  color: white;
  margin: 0;
  font-size: 2.2rem;
  font-weight: 600;
}

.user-info {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  color: white;
  gap: 8px;
}

.user-address {
  font-family: 'Courier New', monospace;
  font-size: 0.9rem;
  opacity: 0.9;
}

.logout-btn {
  background: rgba(255, 255, 255, 0.2);
  color: white;
  border: 1px solid rgba(255, 255, 255, 0.3);
  padding: 10px 20px;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.3s ease;
  font-weight: 500;
}

.logout-btn:hover {
  background: rgba(255, 255, 255, 0.3);
  transform: translateY(-2px);
}

.panels-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
  gap: 25px;
  margin-bottom: 30px;
}

.panel-card {
  background: rgba(255, 255, 255, 0.95);
  border-radius: 15px;
  padding: 30px;
  cursor: pointer;
  transition: all 0.3s ease;
  position: relative;
  overflow: hidden;
  box-shadow: 0 10px 30px rgba(0, 0, 0, 0.1);
}

.panel-card:hover {
  transform: translateY(-8px);
  box-shadow: 0 15px 40px rgba(0, 0, 0, 0.2);
}

.panel-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 5px;
  background: linear-gradient(90deg, #667eea, #764ba2);
}

.panel-icon {
  font-size: 3rem;
  margin-bottom: 20px;
  text-align: center;
}

.panel-title {
  color: #333;
  margin: 0 0 15px 0;
  font-size: 1.4rem;
  font-weight: 600;
}

.panel-content {
  color: #666;
  margin: 0 0 25px 0;
  font-size: 1rem;
  line-height: 1.6;
}

.panel-arrow {
  position: absolute;
  bottom: 25px;
  right: 25px;
  font-size: 1.8rem;
  color: #667eea;
  transition: transform 0.3s ease;
}

.panel-card:hover .panel-arrow {
  transform: translateX(8px);
}

.role-hint {
  text-align: center;
  padding: 25px;
  background: rgba(255, 255, 255, 0.15);
  border-radius: 15px;
  backdrop-filter: blur(10px);
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.1);
}

.role-hint p {
  color: white;
  margin: 0;
  font-size: 1.2rem;
}

.role-admin {
  color: #ffd700;
  font-weight: bold;
}

.role-driver {
  color: #4CAF50;
  font-weight: bold;
}

.role-user {
  color: #2196F3;
  font-weight: bold;
}

.debug-info {
  font-size: 0.9rem;
  color: #ccc;
  margin-top: 10px;
  font-family: 'Courier New', monospace;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .dashboard-header {
    flex-direction: column;
    gap: 20px;
    text-align: center;
  }

  .user-info {
    align-items: center;
  }

  .panels-grid {
    grid-template-columns: 1fr;
    gap: 20px;
  }

  .dashboard-header h1 {
    font-size: 1.8rem;
  }
}
</style>
