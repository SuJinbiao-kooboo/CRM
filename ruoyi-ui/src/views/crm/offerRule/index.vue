<template>
  <div class="app-container">
    <el-alert
      title="规则说明"
      type="info"
      :closable="false"
      show-icon
      style="margin-bottom: 14px"
    >
      <div>
        每个合作方向对应一条规则。消费级/服务器、产品类型、产品品牌三组条件之间为“同时满足”；
        同一组内配置多个值时，命中任意一个即可。任意一组留空表示该条件不限制。
      </div>
      <div style="margin-top: 6px">
        定时任务会自动读取合作方向字典补齐缺失规则，不会覆盖这里已调整过的条件。
        好价Offer规则只展示含“买”的合作方向（对方从我方采购）；INQ规则只展示含“卖”的合作方向（对方向我方供货）。
      </div>
    </el-alert>

    <div class="toolbar">
      <el-radio-group v-model="ruleType" size="small" @change="handleRuleTypeChange">
        <el-radio-button v-for="item in options.ruleTypes" :key="item.value" :label="item.value">
          {{ item.label }}
        </el-radio-button>
      </el-radio-group>
      <div class="toolbar-right">
        <el-button size="mini" icon="el-icon-refresh" @click="getList">刷新</el-button>
        <el-button size="mini" type="success" icon="el-icon-connection" @click="handleSync">同步合作方向</el-button>
        <el-button size="mini" type="primary" icon="el-icon-plus" @click="handleAdd">新增规则</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="ruleList" border stripe>
      <el-table-column label="合作方向" prop="direction" min-width="220" show-overflow-tooltip />
      <el-table-column label="消费级/服务器" width="140" align="center">
        <template slot-scope="scope">
          <el-tag v-if="scope.row.usageSegment" size="mini" :type="scope.row.usageSegment === '服务器' ? 'warning' : 'success'">
            {{ scope.row.usageSegment }}
          </el-tag>
          <span v-else class="muted">不限</span>
        </template>
      </el-table-column>
      <el-table-column label="产品类型" min-width="180">
        <template slot-scope="scope">
          <template v-if="scope.row.productTypes">
            <el-tag v-for="item in splitValues(scope.row.productTypes)" :key="item" size="mini" style="margin: 2px 4px 2px 0">
              {{ item }}
            </el-tag>
          </template>
          <span v-else class="muted">不限</span>
        </template>
      </el-table-column>
      <el-table-column label="产品品牌" min-width="220">
        <template slot-scope="scope">
          <template v-if="scope.row.brands">
            <el-tag v-for="item in splitValues(scope.row.brands)" :key="item" size="mini" type="info" style="margin: 2px 4px 2px 0">
              {{ item }}
            </el-tag>
          </template>
          <span v-else class="muted">不限</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template slot-scope="scope">
          <el-switch v-model="scope.row.enabled" :active-value="1" :inactive-value="0" @change="changeEnabled(scope.row)" />
        </template>
      </el-table-column>
      <el-table-column label="备注" prop="remark" min-width="180" show-overflow-tooltip />
      <el-table-column label="更新时间" prop="updateTime" width="160" align="center" />
      <el-table-column label="操作" width="90" align="center" fixed="right">
        <template slot-scope="scope">
          <el-button type="text" size="mini" icon="el-icon-edit" @click="handleEdit(scope.row)">修改</el-button>
        </template>
      </el-table-column>
    </el-table>

    <pagination
      v-show="total > 0"
      :total="total"
      :page.sync="queryParams.pageNum"
      :limit.sync="queryParams.pageSize"
      @pagination="getList"
    />

    <el-dialog :title="dialogTitle" :visible.sync="dialogOpen" width="720px" append-to-body @closed="resetForm">
      <el-form ref="form" :model="form" :rules="rules" label-width="120px">
        <el-form-item label="合作方向" prop="direction">
          <el-select v-model="form.direction" filterable placeholder="请选择合作方向" style="width: 100%">
            <el-option
              v-for="item in options.directions"
              :key="item.dictValue"
              :label="item.dictLabel"
              :value="item.dictLabel"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="消费级/服务器">
          <el-select v-model="form.usageSegment" clearable placeholder="留空=不限" style="width: 100%">
            <el-option v-for="item in options.usageSegments" :key="item" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item label="产品类型">
          <el-select
            v-model="form.productTypesArr"
            multiple
            filterable
            allow-create
            default-first-option
            clearable
            placeholder="留空=不限；可输入后回车新增"
            style="width: 100%"
          >
            <el-option v-for="item in options.productTypes" :key="item" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item label="产品品牌">
          <el-select
            v-model="form.brandsArr"
            multiple
            filterable
            allow-create
            default-first-option
            clearable
            placeholder="留空=不限；可输入后回车新增"
            style="width: 100%"
          >
            <el-option v-for="item in options.brands" :key="item" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="可选" />
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button @click="dialogOpen = false">取 消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">确 定</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listOfferRule, addOfferRule, updateOfferRule, offerRuleOptions, syncOfferRuleDirections } from '@/api/crm/offerRule'

const emptyForm = () => ({
  id: undefined,
  ruleType: 'GOOD_OFFER',
  direction: '',
  usageSegment: '',
  productTypesArr: [],
  brandsArr: [],
  enabled: 1,
  remark: ''
})

export default {
  name: 'CrmOfferRule',
  data() {
    return {
      loading: false,
      submitting: false,
      ruleType: 'GOOD_OFFER',
      ruleList: [],
      total: 0,
      queryParams: { pageNum: 1, pageSize: 20 },
      options: {
        ruleTypes: [
          { value: 'GOOD_OFFER', label: '好价Offer规则' },
          { value: 'INQ', label: 'INQ规则' }
        ],
        usageSegments: ['消费级', '服务器'],
        productTypes: [],
        brands: [],
        directions: []
      },
      dialogOpen: false,
      dialogTitle: '',
      form: emptyForm(),
      rules: {
        direction: [{ required: true, message: '请选择合作方向', trigger: 'change' }]
      }
    }
  },
  created() {
    this.loadOptions()
    this.getList()
  },
  methods: {
    loadOptions() {
      offerRuleOptions(this.ruleType).then(res => {
        const data = res.data || {}
        this.options = {
          ruleTypes: data.ruleTypes || this.options.ruleTypes,
          usageSegments: data.usageSegments || this.options.usageSegments,
          productTypes: data.productTypes || [],
          brands: data.brands || [],
          directions: data.directions || []
        }
      })
    },
    getList() {
      this.loading = true
      listOfferRule({ ...this.queryParams, ruleType: this.ruleType }).then(res => {
        this.ruleList = res.rows || []
        this.total = res.total || 0
      }).finally(() => { this.loading = false })
    },
    handleRuleTypeChange() {
      this.queryParams.pageNum = 1
      this.loadOptions()
      this.getList()
    },
    handleSync() {
      syncOfferRuleDirections(this.ruleType).then(res => {
        this.$modal.msgSuccess('同步完成，新增 ' + (res.data || 0) + ' 条规则')
        this.getList()
      })
    },
    handleAdd() {
      this.form = { ...emptyForm(), ruleType: this.ruleType }
      this.dialogTitle = '新增' + this.ruleTypeLabel()
      this.dialogOpen = true
    },
    handleEdit(row) {
      this.form = {
        id: row.id,
        ruleType: row.ruleType,
        direction: row.direction,
        usageSegment: row.usageSegment || '',
        productTypesArr: this.splitValues(row.productTypes),
        brandsArr: this.splitValues(row.brands),
        enabled: row.enabled == null ? 1 : row.enabled,
        remark: row.remark || ''
      }
      this.dialogTitle = '修改' + this.ruleTypeLabel()
      this.dialogOpen = true
    },
    submitForm() {
      this.$refs.form.validate(valid => {
        if (!valid) return
        const data = {
          id: this.form.id,
          ruleType: this.ruleType,
          direction: this.form.direction,
          usageSegment: this.form.usageSegment || null,
          productTypes: (this.form.productTypesArr || []).join(','),
          brands: (this.form.brandsArr || []).join(','),
          enabled: this.form.enabled,
          remark: this.form.remark
        }
        this.submitting = true
        const request = data.id ? updateOfferRule(data) : addOfferRule(data)
        request.then(() => {
          this.$modal.msgSuccess(data.id ? '修改成功' : '新增成功')
          this.dialogOpen = false
          this.getList()
        }).finally(() => { this.submitting = false })
      })
    },
    changeEnabled(row) {
      updateOfferRule({
        id: row.id,
        ruleType: row.ruleType,
        direction: row.direction,
        usageSegment: row.usageSegment,
        productTypes: row.productTypes,
        brands: row.brands,
        enabled: row.enabled,
        remark: row.remark
      }).then(() => {
        this.$modal.msgSuccess(row.enabled === 1 ? '已启用' : '已停用')
      }).catch(() => {
        row.enabled = row.enabled === 1 ? 0 : 1
      })
    },
    resetForm() {
      this.form = emptyForm()
      if (this.$refs.form) this.$refs.form.resetFields()
    },
    ruleTypeLabel() {
      const item = this.options.ruleTypes.find(x => x.value === this.ruleType)
      return item ? item.label : '规则'
    },
    splitValues(raw) {
      if (!raw) return []
      return String(raw).split(/[,，/、;；|]/).map(x => x.trim()).filter(Boolean)
    }
  }
}
</script>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.toolbar-right {
  display: flex;
  gap: 6px;
}
.muted {
  color: #909399;
  font-size: 12px;
}
</style>
