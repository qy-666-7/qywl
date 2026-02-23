<script>
import axios from 'axios'
import authService from '@/services/authService'
// 引入 Element UI 消息组件
import { ElMessage } from 'element-plus'

export default {
  name: 'UserLogin',
  data() {
    return {
      loginForm: {
        address: '',
        privateKey: '',
        signature: '',
        challenge: ''
      },
      loading: false,
      error: '',
      step: 'input', // 'input' | 'challenge' | 'signature' | 'verifying'
      challenge: '',
      showSignatureInput: false
    }
  },
  methods: {
    async handleGetChallenge() {
      if (!this.loginForm.address.trim()) {
        this.error = '请输入用户地址'
        return
      }

      // 验证地址格式
      if (!authService.isValidAddress(this.loginForm.address)) {
        this.error = '请输入有效的区块链地址'
        return
      }

      this.loading = true
      this.error = ''

      try {
        // 获取挑战
        const response = await authService.getLoginChallenge(this.loginForm.address)

        // 注意：后端返回的code是字符串"0"表示成功
        if (response.code === "0" || response.code === 0) {
          this.challenge = response.data.challenge
          this.loginForm.challenge = response.data.challenge
          this.step = 'challenge'
          this.showSignatureInput = true
          this.error = ''
        } else {
          throw new Error(response.message || '获取挑战失败')
        }
      } catch (error) {
        this.error = error.message || '获取挑战失败'
        this.step = 'input'
      } finally {
        this.loading = false
      }
    },

    async handleLogin() {
      try {
        // 构造登录请求数据
        const loginRequest = {
          userAddress: this.loginForm.address,
          privateKey: this.loginForm.privateKey,
          signature: this.loginForm.signature,
          challenge: this.loginForm.challenge
        };

        console.log('=== 登录HTTP请求模板 ===');
        console.log('POST http://localhost:8080/user/login');
        console.log('Content-Type: application/json\n');
        console.log(JSON.stringify(loginRequest, null, 2));
        console.log('========================');

        const response = await axios.post('http://localhost:8080/user/login', loginRequest);

        if (response.data.code === '0') {
          // 登录成功后的处理
          console.log('登录成功响应:', response.data);

          // 存储用户私钥到localStorage
          localStorage.setItem('userPrivateKey', loginRequest.privateKey);
          localStorage.setItem('userAddress', loginRequest.userAddress);
          localStorage.setItem('authToken', response.data.data.token);
          localStorage.setItem('sessionId', response.data.data.sessionId);

          // 存储用户信息
          localStorage.setItem('userInfo', JSON.stringify({
            address: loginRequest.userAddress,
            name: response.data.data.userInfo?.name || '',
            email: response.data.data.userInfo?.email || '',
            role: response.data.data.userInfo?.role || 0
          }));

          // 使用 Element UI 的消息提示
          ElMessage.success('登录成功');
          this.$router.push('/dashboard');
        } else {
          ElMessage.error(response.data.message || '登录失败');
        }
      } catch (error) {
        console.error('登录请求失败:', error);
        ElMessage.error('登录请求失败: ' + error.message);
      }
    },

    resetForm() {
      this.loginForm = {
        address: '',
        privateKey: '',
        signature: '',
        challenge: ''
      }
      this.challenge = ''
      this.error = ''
      this.step = 'input'
      this.showSignatureInput = false
    },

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

        <!-- 步骤指示器 -->
        <div class="steps-indicator">
          <div class="step" :class="{ active: step === 'input', completed: step !== 'input' }">
            <span class="step-number">1</span>
            <span class="step-label">输入地址</span>
          </div>
          <div class="step-connector" :class="{ active: step !== 'input' }"></div>
          <div class="step"
               :class="{ active: step === 'challenge', completed: step === 'challenge' }">
            <span class="step-number">2</span>
            <span class="step-label">签名验证</span>
          </div>
        </div>

        <!-- 步骤1: 输入地址获取挑战 -->
        <div v-if="step === 'input'" class="form-step">
          <div class="input-group">
            <label for="userAddress">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none"
                   xmlns="http://www.w3.org/2000/svg">
                <path
                  d="M7 4V2C7 1.45 7.45 1 8 1H16C16.55 1 17 1.45 17 2V4H20C20.55 4 21 4.45 21 5V21C21 21.55 20.55 22 20 22H4C3.45 22 3 21.55 3 21V5C3 4.45 3.45 4 4 4H7ZM9 3V4H15V3H9ZM5 6V20H19V6H5Z"
                  fill="#666" />
              </svg>
              区块链地址
            </label>
            <div class="input-wrapper">
              <input
                type="text"
                id="userAddress"
                v-model="loginForm.address"
                placeholder="请输入您的区块链地址"
                :disabled="loading"
                class="form-input"
              />
            </div>
          </div>

          <div class="button-group">
            <button
              @click="handleGetChallenge"
              class="btn primary"
              :disabled="loading || !loginForm.address.trim()"
              :class="{ loading: loading }"
            >
              <span v-if="loading" class="spinner"></span>
              {{ loading ? '获取中...' : '获取挑战' }}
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

        <!-- 步骤2: 显示挑战并输入签名和私钥 -->
        <div v-else-if="step === 'challenge'" class="challenge-step">
          <div class="challenge-card">
            <div class="challenge-header">
              <svg width="24" height="24" viewBox="0 0 24 24" fill="none"
                   xmlns="http://www.w3.org/2000/svg">
                <path d="M12 1L3 5V11C3 16.55 6.84 21.74 12 23C17.16 21.74 21 16.55 21 11V5L12 1Z"
                      stroke="#1976d2" stroke-width="2" fill="#e3f2fd" />
                <path d="M12 5V12" stroke="#1976d2" stroke-width="2" />
                <path d="M12 16H12.01" stroke="#1976d2" stroke-width="2" />
              </svg>
              <h3>安全挑战</h3>
            </div>

            <div class="challenge-content">
              <div class="challenge-display">
                <div class="challenge-label">挑战消息</div>
                <div class="challenge-text">{{ challenge }}</div>
              </div>

              <div class="info-box">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none"
                     xmlns="http://www.w3.org/2000/svg">
                  <circle cx="12" cy="12" r="10" stroke="#1976d2" stroke-width="2" />
                  <path d="M12 16V12" stroke="#1976d2" stroke-width="2" />
                  <path d="M12 8H12.01" stroke="#1976d2" stroke-width="2" />
                </svg>
                <p>请使用您的私钥对上述挑战消息进行签名，然后将签名结果和私钥填入下方输入框中。</p>
              </div>
            </div>
          </div>

          <div class="input-group">
            <label for="privateKey">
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
            <div class="input-wrapper">
              <input
                type="password"
                id="privateKey"
                v-model="loginForm.privateKey"
                placeholder="请输入您的私钥"
                :disabled="loading"
                class="form-input"
              />
            </div>
          </div>

          <div class="input-group">
            <label for="signature">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none"
                   xmlns="http://www.w3.org/2000/svg">
                <path
                  d="M12 2C13.1 2 14 2.9 14 4C14 5.1 13.1 6 12 6C10.9 6 10 5.1 10 4C10 2.9 10.9 2 12 2Z"
                  fill="#666" />
                <path d="M21 9V7L15 4L9 7V9" stroke="#666" stroke-width="2" />
                <path d="M3 13V15L9 18L15 15V13" stroke="#666" stroke-width="2" />
                <path d="M9 11V13" stroke="#666" stroke-width="2" />
                <path d="M15 11V13" stroke="#666" stroke-width="2" />
              </svg>
              签名结果
            </label>
            <div class="input-wrapper">
              <input
                type="text"
                id="signature"
                v-model="loginForm.signature"
                placeholder="请输入签名结果"
                :disabled="loading"
                class="form-input"
              />
            </div>
          </div>

          <div class="button-group">
            <button
              @click="handleLogin"
              class="btn primary"
              :disabled="loading || !loginForm.signature.trim() || !loginForm.privateKey.trim()"
              :class="{ loading: loading }"
            >
              <span v-if="loading" class="spinner"></span>
              {{ loading ? '验证中...' : '验证登录' }}
            </button>
            <button
              @click="resetForm"
              class="btn outline"
              :disabled="loading"
            >
              重新开始
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.login-wrapper {
  min-height: 50vh;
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

.steps-indicator {
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 30px;
}

.step {
  display: flex;
  flex-direction: column;
  align-items: center;
  position: relative;
}

.step-number {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background-color: #e0e0e0;
  color: #999;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  font-size: 16px;
  margin-bottom: 8px;
  transition: all 0.3s ease;
}

.step.active .step-number {
  background-color: #1976d2;
  color: white;
  box-shadow: 0 4px 12px rgba(25, 118, 210, 0.3);
}

.step.completed .step-number {
  background-color: #4caf50;
  color: white;
}

.step-label {
  font-size: 14px;
  color: #666;
  font-weight: 500;
}

.step.active .step-label {
  color: #1976d2;
  font-weight: 600;
}

.step-connector {
  width: 60px;
  height: 2px;
  background-color: #e0e0e0;
  margin: 0 15px;
  transition: all 0.3s ease;
}

.step-connector.active {
  background-color: #4caf50;
}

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

.input-wrapper {
  position: relative;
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

.btn.outline {
  background: transparent;
  color: #666;
  border: 2px solid #e0e0e0;
}

.btn.outline:hover:not(:disabled) {
  background-color: #f5f5f5;
  border-color: #ccc;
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

.challenge-card {
  background: linear-gradient(135deg, #e3f2fd 0%, #bbdefb 100%);
  border-radius: 16px;
  padding: 25px;
  margin-bottom: 25px;
  border: 1px solid rgba(25, 118, 210, 0.2);
}

.challenge-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 20px;
}

.challenge-header h3 {
  color: #1976d2;
  margin: 0;
  font-size: 1.4rem;
  font-weight: 600;
}

.challenge-display {
  background-color: white;
  border-radius: 12px;
  padding: 20px;
  margin-bottom: 20px;
  border: 1px solid #e0e0e0;
}

.challenge-label {
  font-weight: 600;
  color: #1976d2;
  margin-bottom: 12px;
  font-size: 14px;
}

.challenge-text {
  word-break: break-all;
  font-family: 'Courier New', monospace;
  font-size: 14px;
  color: #333;
  line-height: 1.5;
  padding: 12px;
  background-color: #f8f9fa;
  border-radius: 8px;
  border: 1px dashed #ddd;
}

.info-box {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  background-color: white;
  border-radius: 12px;
  padding: 16px;
  border-left: 4px solid #1976d2;
}

.info-box p {
  margin: 0;
  color: #666;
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

  .steps-indicator {
    margin-bottom: 25px;
  }

  .step-connector {
    width: 40px;
    margin: 0 10px;
  }

  .button-group {
    flex-direction: column;
  }

  .challenge-card {
    padding: 20px;
  }
}
</style>
