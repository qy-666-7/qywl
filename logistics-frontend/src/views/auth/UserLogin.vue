<script>
import authService from '@/services/authService'
import { ElMessage } from 'element-plus'


export default {
  name: 'UserLogin',
  data() {
    return {
      directLogin: {
        address: '',
        privateKey: ''
      },

      loading: false,
      error: '',
    }
  },
  methods: {
    async loginWithPrivateKey() {
      if (!this.directLogin.address.trim()) {
        this.error = '请输入钱包地址'
        return
      }

      if (!this.directLogin.privateKey.trim()) {
        this.error = '请输入私钥'
        return
      }

      if (!authService.isValidAddress(this.directLogin.address)) {
        this.error = '请输入有效的区块链地址'
        return
      }

      this.loading = true
      this.error = ''

      try {
        const loginRequest = {
          userAddress: this.directLogin.address,
          privateKey: this.directLogin.privateKey
        }

        console.log('直接登录请求:', loginRequest)
        const apiClient = authService.getApiClient()
        const response = await apiClient.post('/user/login', loginRequest)



        if (response.data.code === "0" || response.data.code === 0) {
          this.handleLoginSuccess(response.data, this.directLogin)
        } else {
          throw new Error(response.data.message || '登录失败')
        }
      } catch (error) {
        this.error = error.message || '登录失败'
        ElMessage.error(this.error)
      } finally {
        this.loading = false
      }
    },

    // ... existing code ...

    handleLoginSuccess(responseData, loginData) {
      console.log('登录成功响应:', responseData)

      // 保存用户私钥和地址
      localStorage.setItem('userPrivateKey', loginData.privateKey)
      localStorage.setItem('userAddress', loginData.address)

      // 保存认证 Token（关键）
      localStorage.setItem('authToken', responseData.data.token)
      console.log('💾 保存 authToken:', responseData.data.token)

      // 保存用户信息
      localStorage.setItem('userInfo', JSON.stringify({
        address: loginData.address,
        name: responseData.data.userInfo?.name || '',
        email: responseData.data.userInfo?.email || '',
        role: responseData.data.userInfo?.role || 0
      }))

      ElMessage.success('登录成功')
      this.$router.push('/dashboard')
    },
// ... existing code ...
    handleRegister() {
      this.$router.push('/register')
    }
  }
}
</script>

<template>
  <div class="login-wrapper">
    <div class="login-card">
      <div class="card-header">
        <div class="logo">
          <svg width="40" height="40" viewBox="0 0 24 24" fill="none"
               xmlns="http://www.w3.org/2000/svg">
            <path d="M12 2L2 7L12 12L22 7L12 2Z" stroke="#1976d2" stroke-width="2" fill="#e3f2fd" />
            <path d="M2 17L12 22L22 17" stroke="#1976d2" stroke-width="2" />
            <path d="M2 12L12 17L22 12" stroke="#1976d2" stroke-width="2" />
          </svg>
        </div>
        <h1 class="title">区块链物流系统</h1>
        <p class="subtitle">安全登录</p>
      </div>

      <div class="card-body">
        <div v-if="error" class="alert error">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none"
               xmlns="http://www.w3.org/2000/svg">
            <circle cx="12" cy="12" r="10" stroke="#d32f2f" stroke-width="2" />
            <path d="M12 8V12" stroke="#d32f2f" stroke-width="2" />
            <path d="M12 16H12.01" stroke="#d32f2f" stroke-width="2" />
          </svg>
          <span>{{ error }}</span>
        </div>

        <div class="login-form">
          <div class="input-group">
            <label for="directAddress">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none"
                   xmlns="http://www.w3.org/2000/svg">
                <path
                  d="M7 4V2C7 1.45 7.45 1 8 1H16C16.55 1 17 1.45 17 2V4H20C20.55 4 21 4.45 21 5V21C21 21.55 20.55 22 20 22H4C3.45 22 3 21.55 3 21V5C3 4.45 3.45 4 4 4H7Z"
                  fill="#666" />
              </svg>
              钱包地址
            </label>
            <input
              type="text"
              id="directAddress"
              v-model="directLogin.address"
              placeholder="请输入您的区块链地址"
              :disabled="loading"
              class="form-input"
            />
          </div>

          <div class="input-group">
            <label for="directPrivateKey">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none"
                   xmlns="http://www.w3.org/2000/svg">
                <path d="M12 2C13.1 2 14 2.9 14 4C14 5.1 13.1 6 12 6C10.9 6 10 5.1 10 4C10 2.9 10.9 2 12 2Z"
                      fill="#666" />
                <path d="M21 9V7L15 4L9 7V9" stroke="#666" stroke-width="2" />
                <path d="M3 13V15L9 18L15 15V13" stroke="#666" stroke-width="2" />
                <path d="M9 11V13" stroke="#666" stroke-width="2" />
                <path d="M15 11V13" stroke="#666" stroke-width="2" />
              </svg>
              私钥
            </label>
            <input
              type="password"
              id="directPrivateKey"
              v-model="directLogin.privateKey"
              placeholder="请输入您的私钥"
              :disabled="loading"
              class="form-input"
            />
          </div>

          <div class="button-group">
            <button
              @click="loginWithPrivateKey"
              class="btn primary"
              :disabled="loading || !directLogin.address.trim() || !directLogin.privateKey.trim()"
              :class="{ loading: loading }"
            >
              <span v-if="loading" class="spinner"></span>
              {{ loading ? '登录中...' : '登录' }}
            </button>
            <button
              @click="handleRegister"
              class="btn secondary"
              :disabled="loading"
            >
              注册账户
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>



<style scoped>
.login-wrapper {
  min-height: 100vh;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
}

.login-card {
  background: rgba(255, 255, 255, 0.95);
  backdrop-filter: blur(10px);
  border-radius: 20px;
  box-shadow: 0 25px 50px rgba(0, 0, 0, 0.15);
  border: 1px solid rgba(255, 255, 255, 0.2);
  width: 100%;
  max-width: 500px;
  overflow: hidden;
  animation: slideUp 0.5s ease-out;
}

@keyframes slideUp {
  from {
    opacity: 0;
    transform: translateY(30px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.card-header {
  text-align: center;
  padding: 40px 30px 30px;
  background: linear-gradient(135deg, #1976d2 0%, #1565c0 100%);
  color: white;
}

.logo {
  margin-bottom: 20px;
}

.title {
  font-size: 1.8rem;
  font-weight: 600;
  margin: 0 0 8px 0;
  letter-spacing: 0.5px;
}

.subtitle {
  font-size: 1rem;
  opacity: 0.9;
  margin: 0;
  font-weight: 300;
}

.card-body {
  padding: 30px;
}

.alert {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 20px;
  border-radius: 12px;
  margin-bottom: 25px;
  font-weight: 500;
}

.alert.error {
  background-color: #ffebee;
  border: 1px solid #ffcdd2;
  color: #d32f2f;
}

/* 登录方式切换标签 */

.input-group {
  margin-bottom: 25px;
}

.input-group label {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  font-weight: 600;
  color: #333;
  font-size: 1.1em;
}

.form-input {
  width: 100%;
  padding: 16px 20px;
  border: 2px solid #e0e0e0;
  border-radius: 12px;
  font-size: 16px;
  transition: all 0.3s ease;
  background-color: #fafafa;
  box-sizing: border-box;
}

.form-input:focus {
  outline: none;
  border-color: #1976d2;
  background-color: white;
  box-shadow: 0 0 0 4px rgba(25, 118, 210, 0.1);
}

.form-input:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.button-group {
  display: flex;
  gap: 15px;
  margin-top: 20px;
}

.btn {
  flex: 1;
  padding: 16px;
  border: none;
  border-radius: 12px;
  font-size: 16px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.3s ease;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  position: relative;
}

.btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
  transform: none !important;
  box-shadow: none !important;
}

.btn.primary {
  background: linear-gradient(135deg, #1976d2 0%, #1565c0 100%);
  color: white;
  box-shadow: 0 4px 15px rgba(25, 118, 210, 0.3);
}

.btn.primary:hover:not(:disabled) {
  transform: translateY(-2px);
  box-shadow: 0 8px 25px rgba(25, 118, 210, 0.4);
}

.btn.secondary {
  background: linear-gradient(135deg, #4caf50 0%, #43a047 100%);
  color: white;
  box-shadow: 0 4px 15px rgba(76, 175, 80, 0.3);
}

.btn.secondary:hover:not(:disabled) {
  transform: translateY(-2px);
  box-shadow: 0 8px 25px rgba(76, 175, 80, 0.4);
}

.spinner {
  width: 20px;
  height: 20px;
  border: 2px solid rgba(255, 255, 255, 0.3);
  border-radius: 50%;
  border-top-color: white;
  animation: spin 1s ease-in-out infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.info-box-top p {
  margin: 0;
  color: #1565c0;
  line-height: 1.5;
  font-size: 14px;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .login-wrapper {
    padding: 15px;
  }

  .login-card {
    border-radius: 16px;
  }

  .card-header {
    padding: 30px 20px 20px;
  }

  .card-body {
    padding: 25px 20px;
  }

  .title {
    font-size: 1.5rem;
  }

  .button-group {
    flex-direction: column;
  }
}
</style>
