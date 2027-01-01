<script setup>
defineProps({ text: { type: String, required: true } });
</script>
<template>
  <span
    class="record-status"
    :class="{
      'record-status--success':
        /正常|成功|已出库|已确认|已入库|已到齐|已签收|启用/.test(text),
      'record-status--pending': /临期|待|低库存|超库存/.test(text),
      'record-status--error': /已过期|驳回|失败|拒绝/.test(text),
      'record-status--working': /在途|盘点中|部分到货/.test(text),
    }"
    ><i class="record-status-dot" aria-hidden="true"></i>{{ text }}</span
  >
</template>
