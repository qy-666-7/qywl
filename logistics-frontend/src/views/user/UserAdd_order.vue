<script>
import authService from '@/services/authService'
import { ElMessage } from 'element-plus'

export default {
  name: "UserAdd_order",
  data() {
    return {
      form: {
        recipientAddress: '',   // 收货人区块链地址
        senderName: '',         // 发货人姓名
        senderPhone: '',        // 发货人电话
        receiverName: '',       // 收货人姓名
        receiverPhone: '',      // 收货人电话
        origin: '',             // 发货地
        destination: ''         // 目的地
      },
      loading: false,
      error: '',
      success: false,
      recipientError: '',       // 收货人地址校验错误
      checkingRecipient: false, // 正在校验收货人地址
      recipientValid: false,    // 收货人地址是否通过校验
    }
  },
  computed: {
    isFormValid() {
      return this.form.recipientAddress.trim() !== '' &&
        this.isValidAddress(this.form.recipientAddress) &&
        this.recipientValid &&
        this.form.senderName.trim() !== '' &&
        this.form.receiverName.trim() !== '' &&
        this.form.origin.trim() !== '' &&
        this.form.destination.trim() !== '' &&
        this.isValidPhone(this.form.senderPhone) &&
        this.isValidPhone(this.form.receiverPhone)
    }
  },
  methods: {
    // 验证区块链地址格式
    isValidAddress(address) {
      if (!address) return false
      const addressRegex = /^0x[a-fA-F0-9]{40}$/
      return addressRegex.test(address)
    },

    // 验证大陆手机号格式（必填，11位，1开头，第二位3-9）
    isValidPhone(phone) {
      if (!phone || phone.trim() === '') return false
      const phoneRegex = /^1[3-9]\d{9}$/
      return phoneRegex.test(phone)
    },

    // 收货人地址变化时重置校验状态
    onRecipientAddressChange() {
      this.recipientValid = false
      this.recipientError = ''
    },

    // 校验收货人区块链地址
    async validateRecipient() {
      this.recipientError = ''
      this.recipientValid = false

      const address = this.form.recipientAddress.trim()
      if (!address || !this.isValidAddress(address)) {
        return
      }

      // 限制1: 不能是登录用户自己的地址
      const myAddress = authService.getUserAddress()
      if (myAddress && address.toLowerCase() === myAddress.toLowerCase()) {
        this.recipientError = '收货人不能是自己，请输入其他用户的区块链地址'
        return
      }

      // 限制2: 收货人必须是普通用户角色
      this.checkingRecipient = true
      try {
        const apiClient = authService.getApiClient()
        const response = await apiClient.get(`/user/info/${address}`)

        if (response.data && response.data.code === '0') {
          const { name, role } = this.extractUserInfo(response.data.data)

          // 链上未注册的地址，角色和姓名均为默认值
          if (!name || name.trim() === '') {
            this.recipientError = '该地址未在系统中注册，请确认收货人地址是否正确'
            return
          }

          if (role !== 2) {
            this.recipientError = '收货人必须是普通用户角色，当前地址角色不是普通用户'
            return
          }
          // 通过所有校验
          this.recipientValid = true
        } else {
          this.recipientError = '无法获取该地址的用户信息，请确认地址是否正确'
        }
      } catch (err) {
        console.error('校验收货人地址失败:', err)
        this.recipientError = '校验收货人地址时发生错误，请稍后重试'
      } finally {
        this.checkingRecipient = false
      }
    },

    // 从链上用户信息响应中提取用户名和角色
    extractUserInfo(data) {
      let name = ''
      let role = null
      if (!data) return { name, role }

      // 尝试 returnObject 数组格式 [name, email, role, isActive]
      if (data.returnObject && Array.isArray(data.returnObject) && data.returnObject.length >= 3) {
        name = data.returnObject[0] || ''
        role = data.returnObject[2]
      }
      // 尝试 returnABIObject 格式
      if (data.returnABIObject && Array.isArray(data.returnABIObject)) {
        data.returnABIObject.forEach(item => {
          if (item.name === 'name') {
            name = item.stringValue?.value || name
          } else if (item.name === 'role') {
            role = item.numericValue?.value ?? item.value ?? role
          }
        })
      }
      // 尝试 values 字符串格式
      if (data.values && typeof data.values === 'string') {
        try {
          const cleaned = data.values.replace(/^\[|]$/g, '')
          const arr = JSON.parse(`[${cleaned}]`)
          if (Array.isArray(arr) && arr.length >= 3) {
            name = name || arr[0] || ''
            role = role !== null ? role : arr[2]
          }
        } catch (e) { /* ignore */ }
      }
      return { name, role }
    },

    async handleSubmit() {
      this.loading = true;
      this.error = '';
      try {
        if (!authService.isAuthenticated()) {
          throw new Error('请先登录');
        }

        // 提交前再次校验收货人地址
        if (this.recipientError || !this.recipientValid) {
          await this.validateRecipient()
          if (this.recipientError || !this.recipientValid) {
            throw new Error(this.recipientError || '收货人地址校验未通过')
          }
        }

        const privateKey = authService.getUserPrivateKey();
        authService.getUserAddress();

        const requestData = {
          _receiver: this.form.recipientAddress,
          _from: this.form.origin,
          _to: this.form.destination,
          _sName: this.form.senderName,
          _sPhone: this.form.senderPhone,
          _rName: this.form.receiverName,
          _rPhone: this.form.receiverPhone,
          privateKey: privateKey
        };

        console.log('发送创建订单请求:', requestData);
        const apiClient = authService.getApiClient();
        const response = await apiClient.post('/logistics/createOrder', requestData);

        if (response.data.code === '0') {
          this.success = true;
          this.resetForm();
          ElMessage.success('订单创建成功');
          setTimeout(() => {
            this.$router.push('/user/orders');
          }, 3000);
        } else {
          const errorCode = response.data.code || 'UNKNOWN';
          const errorMsg = response.data.message || '创建订单失败';
          throw new Error(`[${errorCode}] ${errorMsg}`);
        }
      } catch (error) {
        console.error('创建订单失败:', error);
        if (error.response) {
          this.error = `服务器错误 (${error.response.status}): ${error.response.data?.message || '请检查后端服务'}`;
        } else if (error.request) {
          this.error = '无法连接到服务器，请确认后端服务已启动 (localhost:8080)';
        } else {
          this.error = error.message || '创建订单失败';
        }
        ElMessage.error(this.error);
      } finally {
        this.loading = false;
      }
    },
    resetForm() {
      this.form = {
        recipientAddress: '',
        senderName: '',
        senderPhone: '',
        receiverName: '',
        receiverPhone: '',
        origin: '',
        destination: ''
      }
    },

    goBack() {
      this.$router.go(-1)
    }
  }
}
</script>

<template>
  <div class="add-order-container">
    <div class="page-header">
      <h1>📦 创建新订单</h1>
      <p>填写订单信息，我们将为您提供优质的物流服务</p>
    </div>

    <!-- 错误提示 -->
    <div v-if="error" class="error-message">
      {{ error }}
      <button @click="error = ''" class="close-error">×</button>
    </div>

    <!-- 成功提示 -->
    <div v-if="success" class="success-message">
      <h3>✅ 订单创建成功！</h3>
      <p>正在跳转到订单列表页面...</p>
    </div>

    <!-- 订单表单 -->
    <form @submit.prevent="handleSubmit" v-if="!success" class="order-form">
      <div class="form-section">
        <h2>收货人信息</h2>

        <div class="form-group">
          <label for="recipientAddress">收货人区块链地址 *</label>
          <input
            id="recipientAddress"
            v-model="form.recipientAddress"
            type="text"
            placeholder="请输入收货人的区块链地址(0x...)"
            :disabled="loading"
            :class="{ 'invalid': form.recipientAddress && (!isValidAddress(form.recipientAddress) || recipientError) }"
            @input="onRecipientAddressChange"
            @blur="validateRecipient"
            required
          />
          <div v-if="form.recipientAddress && !isValidAddress(form.recipientAddress)"
               class="error-hint">
            请输入有效的区块链地址格式(0x开头，42位字符)
          </div>
          <div v-if="checkingRecipient" class="checking-hint">
            正在校验收货人地址...
          </div>
          <div v-if="!checkingRecipient && recipientError" class="error-hint">
            {{ recipientError }}
          </div>
          <div v-if="!checkingRecipient && recipientValid" class="success-hint">
            收货人地址校验通过
          </div>
        </div>

        <div class="form-row">
          <div class="form-group">
            <label for="receiverName">收货人姓名 *</label>
            <input
              id="receiverName"
              v-model="form.receiverName"
              type="text"
              placeholder="请输入收货人姓名"
              :disabled="loading"
              required
            />
          </div>

          <div class="form-group">
            <label for="receiverPhone">收货人电话 *</label>
            <input
              id="receiverPhone"
              v-model="form.receiverPhone"
              type="tel"
              placeholder="请输入11位大陆手机号"
              :disabled="loading"
              required
              :class="{ 'invalid': !isValidPhone(form.receiverPhone) }"
            />
            <div v-if="!isValidPhone(form.receiverPhone)" class="error-hint">
              {{ form.receiverPhone ? '请输入有效的11位大陆手机号' : '请输入收货人电话' }}
            </div>
          </div>
        </div>
      </div>

      <div class="form-section">
        <h2>发货人信息</h2>

        <div class="form-row">
          <div class="form-group">
            <label for="senderName">发货人姓名 *</label>
            <input
              id="senderName"
              v-model="form.senderName"
              type="text"
              placeholder="请输入发货人姓名"
              :disabled="loading"
              required
            />
          </div>

          <div class="form-group">
            <label for="senderPhone">发货人电话 *</label>
            <input
              id="senderPhone"
              v-model="form.senderPhone"
              type="tel"
              placeholder="请输入11位大陆手机号"
              :disabled="loading"
              required
              :class="{ 'invalid': !isValidPhone(form.senderPhone) }"
            />
            <div v-if="!isValidPhone(form.senderPhone)" class="error-hint">
              {{ form.senderPhone ? '请输入有效的11位大陆手机号' : '请输入发货人电话' }}
            </div>
          </div>
        </div>
      </div>

      <div class="form-section">
        <h2>物流信息</h2>

        <div class="form-row">
          <div class="form-group">
            <label for="origin">发货地 *</label>
            <input
              id="origin"
              v-model="form.origin"
              type="text"
              placeholder="请输入发货地址"
              :disabled="loading"
              required
            />
          </div>

          <div class="form-group">
            <label for="destination">目的地 *</label>
            <input
              id="destination"
              v-model="form.destination"
              type="text"
              placeholder="请输入收货地址"
              :disabled="loading"
              required
            />
          </div>
        </div>
      </div>

      <div class="form-actions">
        <button
          type="button"
          @click="goBack"
          class="btn-cancel"
          :disabled="loading"
        >
          取消
        </button>
        <button
          type="submit"
          class="btn-submit"
          :disabled="loading || !isFormValid"
        >
          {{ loading ? '提交中...' : '创建订单' }}
        </button>
      </div>
    </form>
  </div>
</template>

<style scoped>
.add-order-container {
  max-width: 800px;
  margin: 0 auto;
  padding: 20px;
  background: #f5f7fa;
  min-height: 100vh;
}

.page-header {
  text-align: center;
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

.success-message {
  background: #efe;
  border: 1px solid #cec;
  color: #27ae60;
  padding: 20px;
  border-radius: 8px;
  margin-bottom: 20px;
  text-align: center;
}

.success-message h3 {
  margin: 0 0 10px 0;
}

.order-form {
  background: white;
  border-radius: 12px;
  padding: 30px;
  box-shadow: 0 2px 10px rgba(0,0,0,0.1);
}

.form-section {
  margin-bottom: 30px;
}

.form-section h2 {
  color: #2c3e50;
  margin: 0 0 20px 0;
  padding-bottom: 10px;
  border-bottom: 2px solid #3498db;
}

.form-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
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

.form-group input,
.form-group select,
.form-group textarea {
  width: 100%;
  padding: 12px;
  border: 2px solid #ddd;
  border-radius: 6px;
  font-size: 16px;
  transition: border-color 0.3s;
}

.form-group input:focus,
.form-group select:focus,
.form-group textarea:focus {
  outline: none;
  border-color: #3498db;
  box-shadow: 0 0 0 2px rgba(52, 152, 219, 0.2);
}

.form-group input.invalid {
  border-color: #e74c3c;
  box-shadow: 0 0 0 2px rgba(231, 76, 60, 0.2);
}

.error-hint {
  color: #e74c3c;
  font-size: 14px;
  margin-top: 5px;
}

.checking-hint {
  color: #3498db;
  font-size: 14px;
  margin-top: 5px;
}

.success-hint {
  color: #27ae60;
  font-size: 14px;
  margin-top: 5px;
}

.form-actions {
  display: flex;
  gap: 15px;
  justify-content: flex-end;
  margin-top: 30px;
  padding-top: 20px;
  border-top: 1px solid #eee;
}

.btn-cancel, .btn-submit {
  padding: 12px 24px;
  border: none;
  border-radius: 6px;
  font-size: 16px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.3s;
}

.btn-cancel {
  background: #95a5a6;
  color: white;
}

.btn-cancel:hover:not(:disabled) {
  background: #7f8c8d;
}

.btn-cancel:disabled {
  background: #bdc3c7;
  cursor: not-allowed;
}

.btn-submit {
  background: #3498db;
  color: white;
}

.btn-submit:hover:not(:disabled) {
  background: #2980b9;
  transform: translateY(-2px);
}

.btn-submit:disabled {
  background: #bdc3c7;
  cursor: not-allowed;
  transform: none;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .add-order-container {
    padding: 15px;
  }

  .form-row {
    grid-template-columns: 1fr;
    gap: 0;
  }

  .form-actions {
    flex-direction: column;
  }

  .page-header h1 {
    font-size: 1.5rem;
  }
}
</style>
