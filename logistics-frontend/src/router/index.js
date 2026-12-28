import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    //登录
    {
      path:'/login',
      name:'login',
      component: () => import('../views/auth/UserLogin.vue')
    },
    //注册
    {
      path:'/register',
      name:'register',
      component: () => import('../views/auth/UserRegister.vue')
    },
    //首页
    {
      path:'/dashboard',
      name:'dashboard',
      component: () => import('../views/admin/AdminDashboard.vue'),
      meta: {
        requiresAuth: true
      }
    },
    //用户列表
    {
      path:'/admin/users',
      name:'admin.users',
      component: () => import('../views/admin/AdminUsers.vue'),
      meta: {
        requiresAuth: true
      }
    },
    //所有订单列表
    {
      path:'/admin/orders',
      name:'admin.orders',
      component: () => import('../views/admin/AdminOrders.vue'),
      meta: {
        requiresAuth: true
      }
    },
    //司机分配
    {
      path:'/admin/vehicles',
      name:'admin.vehicles',
      component: () => import('../views/admin/AdminVehicles.vue'),
      meta: {
        requiresAuth: true
      }
    },
    //创建订单
    {
      path:'/user/add',
      name:'user.add',
      component: () => import('../views/user/UserAdd_order.vue'),
      meta: {
        requiresAuth: true
      }
    },
    //查看个人订单
    {
      path:'/user/orders',
      name:'user.orders',
      component: () => import('../views/user/UserOrder.vue'),
      meta: {
        requiresAuth: true
      }
    },
    //司机查看历史订单
    {
      path:'/driver/history',
      name:'driver.history',
      component: () => import('../views/driver/DriverHistory.vue'),
      meta: {
        requiresAuth: true
      }
    }


  ],
})

export default router
