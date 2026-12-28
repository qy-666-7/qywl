import './assets/main.css'

import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import axios from 'axios'

// 全局配置：允许携带 Cookie
axios.defaults.withCredentials = true
axios.defaults.crossDomain = true

const app = createApp(App)

app.use(router)
app.use(ElementPlus)

app.mount('#app')
