// authService.js
import axios from 'axios'

// 配置 axios 基础 URL
const API_BASE_URL = 'http://localhost:8080'

// 创建 axios 实例
const apiClient = axios.create({
  baseURL: API_BASE_URL,
  timeout: 10000,
  headers: {
    'Content-Type': 'application/json'
  }
})

// 添加请求拦截器，自动添加 token
apiClient.interceptors.request.use(
  config => {
    const token = localStorage.getItem('authToken')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
      console.log('📤 发送请求 - Token:', token.substring(0, 30) + '...')
    } else {
      console.log('⚠️ 未找到 Token')
    }

    console.log('📤 请求详情:', {
      url: config.url,
      method: config.method,
      hasAuth: !!token
    })

    return config
  },
  error => {
    return Promise.reject(error)
  }
)

// 添加响应拦截器，处理认证失败
apiClient.interceptors.response.use(
  response => response,
  error => {
    if (error.response?.status === 401) {
      // Token 过期或无效，清除认证信息并跳转到登录页
      localStorage.removeItem('userPrivateKey')
      localStorage.removeItem('userAddress')
      localStorage.removeItem('authToken')
      localStorage.removeItem('sessionId')
      localStorage.removeItem('userInfo')
      window.location.href = '/login'
    }
    return Promise.reject(error)
  }
)

const authService = {
  // 用户注册 - 真实 API 调用
  async register(userData) {
    try {
      console.log('调用后端注册接口:', userData)
      const response = await apiClient.post('/user/register', userData)
      console.log('后端响应:', response.data)
      return response.data
    } catch (error) {
      console.error('注册请求失败:', error)
      throw new Error(error.response?.data?.message || '注册失败')
    }
  },

  // 获取登录挑战
  async getLoginChallenge(userAddress) {
    try {
      console.log('获取登录挑战:', userAddress)
      const response = await apiClient.get(`/user/challenge/${userAddress}`)
      console.log('挑战响应:', response.data)
      return response.data
    } catch (error) {
      console.error('获取挑战失败:', error)
      throw new Error(error.response?.data?.message || '获取挑战失败')
    }
  },

  // 使用签名登录验证
  async loginWithSignature(userAddress, challenge, signature) {
    try {
      console.log('验证签名登录:', { userAddress, challenge, signature })
      const requestData = {
        userAddress: userAddress,
        challenge: challenge,
        signature: signature
      }
      const response = await apiClient.post('/user/login-with-signature', requestData)
      console.log('登录验证响应:', response.data)
      return response.data
    } catch (error) {
      console.error('签名登录失败:', error)
      throw new Error(error.response?.data?.message || '登录验证失败')
    }
  },

  // 地址格式验证
  isValidAddress(address) {
    if (!address) return false
    // 简单的以太坊地址验证（0x 开头，42 位长度）
    const addressRegex = /^0x[a-fA-F0-9]{40}$/
    return addressRegex.test(address)
  },

  // 地址标准化
  normalizeAddress(address) {
    if (!address) return null
    let cleanAddress = address.trim().toLowerCase()
    if (!cleanAddress.startsWith('0x')) {
      cleanAddress = '0x' + cleanAddress
    }
    return cleanAddress
  },

  // 登出
  logout() {
    localStorage.removeItem('userAddress')
    localStorage.removeItem('authToken')
    localStorage.removeItem('userInfo')
  },

  // 获取当前用户信息
  getCurrentUser() {
    const address = localStorage.getItem('userAddress')
    const token = localStorage.getItem('authToken')
    const userInfo = JSON.parse(localStorage.getItem('userInfo') || '{}')

    if (address && token) {
      return {
        address,
        token,
        ...userInfo
      }
    }
    return null
  },

  // 检查是否已认证
  isAuthenticated() {
    return !!localStorage.getItem('userAddress') && !!localStorage.getItem('authToken')
  },

  // 获取用户私钥
  getUserPrivateKey() {
    return localStorage.getItem('userPrivateKey')
  },

  getUserAddress() {
    return localStorage.getItem('userAddress')
  },

  getAuthToken() {
    return localStorage.getItem('authToken')
  },

  // 清除所有认证信息
  clearAuthData() {
    localStorage.removeItem('userPrivateKey')
    localStorage.removeItem('userAddress')
    localStorage.removeItem('authToken')
    localStorage.removeItem('sessionId')
    localStorage.removeItem('userInfo')
  },

  // 导出 apiClient 供其他组件使用
  getApiClient() {
    return apiClient
  }
}

export default authService
