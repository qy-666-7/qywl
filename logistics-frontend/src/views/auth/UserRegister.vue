<template>
  <div class="register-container">
    <h2>用户注册</h2>

    <div v-if="error" class="error-message">
      {{ error }}
    </div>

    <div v-if="success" class="success-message">
      <h3>🎉 注册成功！</h3>

      <div class="result-section">
        <h4>🔐 您的区块链地址：</h4>
        <div class="data-display address-field">
          {{ userAddress }}
        </div>
        <div class="field-info">长度: {{ userAddress.length }} 位</div>
      </div>

      <div class="result-section">
        <h4>🔑 您的私钥：</h4>
        <div class="data-display private-key-field">
          {{ privateKey }}
        </div>
        <div class="field-info warning">⚠️ 请妥善保管此私钥，切勿泄露给他人</div>
      </div>

      <div class="result-section">
        <h4>🔗 交易哈希：</h4>
        <div class="data-display hash-field">
          {{ transactionHash }}
        </div>
        <div class="field-info">长度: {{ transactionHash.length }} 位</div>
      </div>

      <div class="result-section" v-if="importantNotes && importantNotes.length > 0">
        <h4>📋 重要提示：</h4>
        <ul class="notes-list">
          <li v-for="(note, index) in importantNotes" :key="index">
            {{ note }}
          </li>
        </ul>
      </div>

      <div class="countdown">
        <p>⏳ 正在跳转到登录页面...</p>
      </div>
    </div>

    <form @submit.prevent="handleRegister" v-if="!success">
      <div class="form-group">
        <label for="name">姓名:</label>
        <input
          type="text"
          id="name"
          v-model="form.name"
          placeholder="请输入姓名"
          :disabled="loading"
        />
      </div>

      <div class="form-group">
        <label for="email">邮箱:</label>
        <input
          type="email"
          id="email"
          v-model="form.email"
          placeholder="请输入邮箱"
          :disabled="loading"
        />
      </div>

      <!-- 添加用户角色选择功能 -->
      <div class="form-group">
        <label for="role">用户角色:</label>
        <select
          id="role"
          v-model="form.role"
          :disabled="loading"
          class="role-select"
        >
          <option value="" disabled>请选择用户角色</option>
          <option :value="2">普通用户</option>
          <option :value="1">司机</option>
        </select>
        <div class="role-description">
          <p v-if="form.role === 2">普通用户：可以查看订单和物流信息</p>
          <p v-else-if="form.role === 1">司机：可以接单、更新配送状态</p>
        </div>
      </div>

      <div class="button-group">
        <button
          type="submit"
          class="register-btn"
          :disabled="loading || !isFormValid"
        >
          {{ loading ? '注册中...' : '注册' }}
        </button>
        <button
          type="button"
          @click="goBack"
          class="back-btn"
          :disabled="loading"
        >
          返回登录
        </button>
      </div>
    </form>
  </div>
</template>

<script>
import authService from '@/services/authService'

export default {
  name: 'UserRegister',
  data() {
    return {
      form: {
        name: '',
        email: '',
        role: '' // 默认为空，强制用户选择
      },
      loading: false,
      error: '',
      success: false,
      userAddress: '',
      privateKey: '',
      transactionHash: '',
      importantNotes: [],
      rawData: null
    }
  },
  computed: {
    // 计算属性：检查表单是否有效
    isFormValid() {
      return this.form.name.trim() !== '' &&
        this.form.email.trim() !== '' &&
        this.form.role !== '' &&
        this.isValidEmail(this.form.email)
    }
  },
  methods: {
    async handleRegister() {
      // 表单验证
      if (!this.form.name.trim()) {
        this.error = '请输入姓名'
        return
      }

      if (!this.form.email.trim()) {
        this.error = '请输入邮箱'
        return
      }

      if (!this.isValidEmail(this.form.email)) {
        this.error = '请输入有效的邮箱地址'
        return
      }

      if (!this.form.role) {
        this.error = '请选择用户角色'
        return
      }

      this.loading = true
      this.error = ''
      this.success = false

      try {
        const response = await authService.register({
          _name: this.form.name,
          _email: this.form.email,
          _role: parseInt(this.form.role) // 确保传递数字类型
        })

        console.log('=== 后端响应详情 ===')
        console.log('完整响应:', response)
        console.log('响应数据:', response.data)
        console.log('嵌套数据:', response.data.data)
        console.log('==================')

        // 正确解析嵌套的数据结构
        const registrationData = response.data.data || response.data

        if (!registrationData) {
          throw new Error('后端返回数据为空')
        }

        this.userAddress = registrationData.userAddress || ''
        this.privateKey = registrationData.privateKey || ''
        this.transactionHash = registrationData.transactionHash || ''
        this.importantNotes = Array.isArray(registrationData.importantNotes)
          ? registrationData.importantNotes
          : []

        if (!this.userAddress) {
          throw new Error('未收到用户地址')
        }

        console.log('=== 解析结果 ===')
        console.log('用户地址:', this.userAddress, '| 长度:', this.userAddress.length)
        console.log('私钥:', this.privateKey, '| 长度:', this.privateKey.length)
        console.log('交易哈希:', this.transactionHash, '| 长度:', this.transactionHash.length)
        console.log('提示数量:', this.importantNotes.length)
        console.log('==============')

        this.rawData = response
        this.success = true
        this.error = ''


        setTimeout(() => {
          this.$router.push('/login')
        }, 30000)

      } catch (error) {
        console.error('注册过程出错:', error)
        this.error = error.message || '注册失败'
        this.success = false
      } finally {
        this.loading = false
      }
    },

    showRegistrationSuccess() {
      let message = `🎉 注册成功！\n\n`
      message += `👤 用户角色: ${this.getRoleName(this.form.role)}\n\n`
      message += `🔐 您的区块链地址：\n${this.userAddress}\n\n`
      message += `🔗 交易哈希：\n${this.transactionHash}\n\n`
      message += '📋 重要提示：\n'

      if (Array.isArray(this.importantNotes) && this.importantNotes.length > 0) {
        this.importantNotes.forEach((note, index) => {
          message += `${index + 1}. ${note}\n`
        })
      } else {
        message += '暂无特殊提示\n'
      }

      alert(message)
    },

    // 获取角色名称
    getRoleName(roleValue) {
      const roles = {
        '1': '普通用户',
        '2': '司机',
        '3': '管理员'
      }
      return roles[roleValue] || '未知角色'
    },

    isValidEmail(email) {
      const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
      return emailRegex.test(email)
    },

    goBack() {
      this.$router.push('/login')
    }
  }
}
</script>

<style scoped>
.register-container {
  max-width: 650px;
  margin: 50px auto;
  padding: 30px;
  border: 1px solid #ccc;
  border-radius: 8px;
  box-shadow: 0 2px 15px rgba(0, 0, 0, 0.1);
  background-color: #fff;
}

.result-section {
  margin: 25px 0;
  padding: 20px;
  background-color: #f8f9fa;
  border-radius: 8px;
  border-left: 4px solid #28a745;
}

.result-section h4 {
  margin-top: 0;
  color: #28a745;
  font-size: 1.1em;
}

.data-display {
  font-family: 'Courier New', monospace;
  background-color: #e9ecef;
  padding: 12px;
  border-radius: 4px;
  word-break: break-all;
  font-size: 0.9em;
  margin: 10px 0;
}

.field-info {
  color: #6c757d;
  font-size: 0.85em;
  font-style: italic;
}

.notes-list {
  margin: 10px 0;
  padding-left: 20px;
}

.notes-list li {
  margin: 8px 0;
  color: #495057;
  line-height: 1.4;
}

.countdown {
  text-align: center;
  margin-top: 25px;
  padding: 15px;
  background-color: #d4edda;
  border-radius: 4px;
  color: #155724;
}

.form-group {
  margin-bottom: 20px;
}

.form-group label {
  display: block;
  margin-bottom: 8px;
  font-weight: 600;
  color: #333;
}

.form-group input,
.form-group select {
  width: 100%;
  padding: 12px;
  border: 1px solid #ddd;
  border-radius: 4px;
  font-size: 16px;
  transition: border-color 0.3s;
}

.form-group input:focus,
.form-group select:focus {
  outline: none;
  border-color: #007bff;
  box-shadow: 0 0 0 2px rgba(0, 123, 255, 0.25);
}

.data-display {
  font-family: 'Courier New', monospace;
  background-color: #e9ecef;
  padding: 12px;
  border-radius: 4px;
  word-break: break-all;
  font-size: 0.9em;
  margin: 10px 0;
}

.private-key-field {
  background-color: #fff3cd;
  border: 2px solid #ffc107;
}

.field-info {
  color: #6c757d;
  font-size: 0.85em;
  font-style: italic;
}

.field-info.warning {
  color: #856404;
  background-color: #fff3cd;
  padding: 8px;
  border-radius: 4px;
  border-left: 3px solid #ffc107;
  font-weight: 500;
}


/* 角色选择样式 */
.role-select {
  background-color: white;
  cursor: pointer;
}

.role-description {
  margin-top: 10px;
  padding: 10px;
  background-color: #e3f2fd;
  border-radius: 4px;
  border-left: 3px solid #2196f3;
}

.role-description p {
  margin: 5px 0;
  color: #1976d2;
  font-size: 0.9em;
}

.button-group {
  display: flex;
  gap: 15px;
  margin-top: 30px;
}

.register-btn, .back-btn {
  flex: 1;
  padding: 14px;
  border: none;
  border-radius: 4px;
  font-size: 16px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.3s;
}

.register-btn {
  background-color: #28a745;
  color: white;
}

.register-btn:hover:not(:disabled) {
  background-color: #218838;
}

.register-btn:disabled {
  background-color: #6c757d;
  cursor: not-allowed;
  opacity: 0.7;
}

.back-btn {
  background-color: #6c757d;
  color: white;
}

.back-btn:hover:not(:disabled) {
  background-color: #5a6268;
}

.error-message {
  color: #721c24;
  background-color: #f8d7da;
  border: 1px solid #f5c6cb;
  padding: 15px;
  border-radius: 4px;
  margin-bottom: 20px;
}

.success-message {
  color: #155724;
  background-color: #d4edda;
  border: 1px solid #c3e6cb;
  padding: 25px;
  border-radius: 8px;
  margin-bottom: 20px;
}

.success-message h3 {
  margin-top: 0;
  color: #155724;
  text-align: center;
  font-size: 1.4em;
}
</style>

