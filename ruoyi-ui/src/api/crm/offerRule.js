import request from '@/utils/request'

export function listOfferRule(query) {
  return request({ url: '/crm/offerRule/list', method: 'get', params: query })
}

export function getOfferRule(id) {
  return request({ url: '/crm/offerRule/' + id, method: 'get' })
}

export function addOfferRule(data) {
  return request({ url: '/crm/offerRule', method: 'post', data: data })
}

export function updateOfferRule(data) {
  return request({ url: '/crm/offerRule', method: 'put', data: data })
}

export function delOfferRule(id) {
  return request({ url: '/crm/offerRule/' + id, method: 'delete' })
}

export function offerRuleOptions(ruleType) {
  return request({ url: '/crm/offerRule/options', method: 'get', params: { ruleType: ruleType } })
}

export function syncOfferRuleDirections(ruleType) {
  return request({ url: '/crm/offerRule/sync', method: 'post', params: { ruleType: ruleType } })
}
