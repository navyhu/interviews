import {createApp} from 'vue'
import {createI18n} from 'vue-i18n'
import App from './App.vue'
import './style.css'

const labels = {
  children:['小类','Subcategories'],createChild:['创建小类','Create subcategory'],moveChild:['调整小类','Change subcategory'],
  difficulty:['题目难度','Difficulty'],EASY:['初级','Easy'],MEDIUM:['中级','Medium'],HARD:['高级','Hard'],EXPERT:['专家','Expert'],UNRATED:['未分级','Unrated'],
  hideExcluded:['隐藏已排除的题目','Hide excluded questions'],excluded:['已排除','Excluded'],exclude:['暂时排除','Exclude for me'],restore:['恢复题目','Restore'],
  excludedNotice:['已从我的练习中排除','Excluded from my practice'],restoredNotice:['已恢复到我的练习','Restored to my practice'],
  library:['题库','Library'],login:['登录','Sign in'],register:['注册','Register'],logout:['退出','Sign out'],
  'reset-password':['重设密码','Reset password'],send:['获取验证码','Send code'],code:['验证码','Verification code'],
  emailTaken:['该邮箱已注册或已保留，请登录或重设密码','Email already registered or reserved. Sign in or reset your password.'],
  invalidRegistration:['请检查邮箱格式，密码需为 8 至 128 位','Check your email format and use an 8–128 character password.'],
  password:['密码（至少 8 位）','Password (8+ characters)'],email:['邮箱','Email'],admin:['管理','Manage'],
  categories:['面试分类','Categories'],levels:['掌握程度','Mastery'],all:['全部','All'],random:['随机练习','Shuffle'],
  MASTERED:['完全掌握','Mastered'],PARTIAL:['部分掌握','Learning'],UNFAMILIAR:['不熟悉','Unfamiliar'],UNSEEN:['未标记','Unmarked'],
  filter:['筛选','Filters'],apply:['查看题目','View questions'],answer:['参考答案','Answer'],analysis:['思路分析','Explanation'],
  reveal:['查看答案','Show answer'],hide:['收起答案','Hide answer'],next:['下一题','Next'],empty:['没有符合条件的题目','No matching questions'],
  practice:['面试练习','Interview practice'],draft:['代码草稿（刷新后清空）','Code draft (cleared on refresh)'],copy:['复制','Copy'],
  openKama:['在卡码网做题 ↗','Open KamaCoder ↗'],
  open:['在 LeetCode 做题 ↗','Open LeetCode ↗'],mark:['我的掌握程度','My progress'],signin:['登录以保存进度','Sign in to track progress'],
  create:['创建分类','Create category'],save:['保存','Save'],review:['导入需审核','Review imports'],publish:['发布','Publish'],
  key:['生成 API Key','Generate API key'],revoke:['撤销','Revoke'],pending:['待审核','Pending review'],add:['添加题目','Add question'],
  error:['操作失败，请检查输入和访问权限','Request failed. Check input and permissions'],done:['完成','Done'],back:['返回','Back'],
  title:['标题','Title'],prompt:['题干','Question'],topic:['知识点','Topic'],image:['上传图片','Upload image'],limit:['操作过于频繁，请稍后重试','Too many requests. Try again later'],
  programmingLanguage:['编程语言','Programming language'],
  solutionCode:['解法代码','Solution code'],timeComplexity:['时间复杂度','Time complexity'],spaceComplexity:['空间复杂度','Space complexity'],
  addSolution:['添加解法','Add solution'],removeSolution:['删除解法','Remove solution'],
  maintenance:['允许创建大类和小类、修改、移出、归档和恢复题目','Allow creating categories and subcategories, editing, detaching, archiving and restoring questions'],
  approve:['批准','Approve'],reject:['拒绝','Reject'],UPDATE:['修改','Edit'],ARCHIVE:['归档','Archive'],RESTORE:['恢复','Restore'],DETACH:['移出分类','Remove from category'],
  batch:['练习题数','Practice size'],wrap:['换行','Wrap'],sources:['来源','Sources'],slug:['英文标识','Slug'],end:['结束练习','End practice']
}
const messages=Object.fromEntries(['zh-CN','en'].map((l,i)=>[l,Object.fromEntries(Object.entries(labels).map(([k,v])=>[k,v[i]]))]))
createApp(App).use(createI18n({legacy:false,locale:localStorage.lang||(navigator.language.startsWith('en')?'en':'zh-CN'),messages})).mount('#app')
