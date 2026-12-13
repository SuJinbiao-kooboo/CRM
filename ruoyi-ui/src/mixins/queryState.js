const CACHE_PREFIX = 'crm:query-state:v1:'

function clone(value) {
  try {
    return JSON.parse(JSON.stringify(value))
  } catch (error) {
    return undefined
  }
}

function isPlainObject(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

export default {
  created() {
    this.__isQueryStatePage = !!(this.$vnode && this.$vnode.data && this.$vnode.data.routerView)
    if (this.__isQueryStatePage && this.$route && this.$route.path) {
      this.__queryStateKey = CACHE_PREFIX + this.$route.path
    }
    this.restoreQueryState()
  },
  deactivated() {
    this.persistQueryState()
  },
  beforeDestroy() {
    this.persistQueryState()
  },
  methods: {
    restoreQueryState() {
      if (!this.__isQueryStatePage || !isPlainObject(this.queryParams) || !this.__queryStateKey) {
        return false
      }
      let state = null
      try {
        state = JSON.parse(window.sessionStorage.getItem(this.__queryStateKey) || 'null')
      } catch (error) {
        state = null
      }
      if (!isPlainObject(state)) {
        return false
      }
      if (isPlainObject(state.queryParams)) {
        Object.keys(state.queryParams).forEach(key => {
          if (Object.prototype.hasOwnProperty.call(this.queryParams, key)) {
            this.$set(this.queryParams, key, state.queryParams[key])
          }
        })
      }
      if (typeof state.showSearch === 'boolean') {
        this.showSearch = state.showSearch
      }
      if (Array.isArray(state.dateRange)) {
        this.dateRange = state.dateRange.slice()
      }
      if (Array.isArray(state.daterange)) {
        this.daterange = state.daterange.slice()
      }
      return true
    },
    persistQueryState() {
      if (!this.__isQueryStatePage || !isPlainObject(this.queryParams) || !this.__queryStateKey) {
        return
      }
      const state = { queryParams: clone(this.queryParams) }
      if (typeof this.showSearch === 'boolean') {
        state.showSearch = this.showSearch
      }
      if (Array.isArray(this.dateRange)) {
        state.dateRange = clone(this.dateRange)
      }
      if (Array.isArray(this.daterange)) {
        state.daterange = clone(this.daterange)
      }
      try {
        window.sessionStorage.setItem(this.__queryStateKey, JSON.stringify(state))
      } catch (error) {
        // 忽略存储空间不足等异常，查询条件缓存不能影响页面本身。
      }
    }
  }
}
