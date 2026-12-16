/** bot 白名单。与后端 application.properties 的 hermes.tools.bots 同步维护。 */
export const BOT_WHITELIST = ['code', 'winbot'];

/** 状态筛选选项(空串=全部)。status 为后端小写枚举值。 */
export const STATUS_FILTER_OPTIONS = [
  { value: '', label: '全部' },
  { value: 'pending', label: '待派单' },
  { value: 'running', label: '运行中' },
  { value: 'done', label: '已完成' },
  { value: 'failed', label: '失败' },
  { value: 'cancelled', label: '已取消' },
];

/** 状态展示文案。 */
export const STATUS_LABEL = {
  pending: '待派单',
  running: '运行中',
  done: '已完成',
  failed: '失败',
  cancelled: '已取消',
};

/** 状态 → Element Plus 标签类型。 */
export const STATUS_TAG_TYPE = {
  pending: 'info',
  running: 'warning',
  done: 'success',
  failed: 'danger',
  cancelled: 'info',
};
