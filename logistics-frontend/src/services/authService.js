// authService.js
import axios from 'axios'

// 配置axios基础URL
const API_BASE_URL = 'http://localhost:8080'

const authService = {
  // 用户注册 - 真实API调用
  async register(userData) {
    try {
      console.log('调用后端注册接口:', userData)
      const response = await axios.post(`${API_BASE_URL}/user/register`, userData)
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
      const response = await axios.get(`${API_BASE_URL}/user/challenge/${userAddress}`)
      console.log('挑战响应:', response.data)
      return response.data
    } catch (error) {
      console.error('获取挑战失败:', error)
      throw new Error(error.response?.data?.message || '获取挑战失败')
    }
  },

  // 使用签名登录验证
  async loginWithSignature(userAddress, challenge,signature) {
    try {
      console.log('验证签名登录:', { userAddress,challenge, signature })
      const requestData = {
        userAddress: userAddress,
        challenge: challenge,
        signature: signature
      }
      const response = await axios.post(`${API_BASE_URL}/user/login-with-signature`, requestData)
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
    // 简单的以太坊地址验证（0x开头，42位长度）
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
  }
}

export default authService
