--liquibase formatted sql
--changeset interviews:1
create table users(email text primary key, password_hash text not null, locale text, revision int default 0);
create table codes(email text, purpose text, digest text, sent bigint, attempts int, primary key(email,purpose));
create table categories(slug text primary key, labels text not null);
create table questions(id text primary key, external_id text unique, fingerprint text unique, content text not null, status text not null);
create table translations(question_id text references questions(id), locale text, body text not null, primary key(question_id,locale));
create table membership(question_id text references questions(id), slug text references categories(slug), primary key(question_id,slug));
create index category_questions on membership(slug,question_id);
create table progress(email text references users(email), question_id text references questions(id), level text, primary key(email,question_id));
create table agent_keys(id text primary key, digest text unique, expires bigint);
create table settings(id int primary key, review int);
insert into settings values(1,0);
insert into categories values ('java','{"en":"Java","zh-CN":"Java"}'),('cpp','{"en":"C++","zh-CN":"C++"}'),('spring','{"en":"Spring","zh-CN":"Spring"}'),('cloud','{"en":"Cloud","zh-CN":"云计算"}'),('container','{"en":"Containers","zh-CN":"容器"}'),('leetcode','{"en":"LeetCode","zh-CN":"力扣"}');
insert into questions values('map','java/hashmap/key-mutation','java/hashmap/key-mutation','{"categorySlugs":["java"],"topics":[{"slug":"hash","translations":{"zh-CN":{"name":"哈希表"},"en":{"name":"Hash table"}}}]}','PUBLISHED');
insert into membership values('map','java');
insert into translations values('map','zh-CN','{"title":"HashMap 的键可以修改吗？","promptMd":"插入后修改键的 hashCode 会发生什么？","answerMd":"即使用同一个对象查询，也可能找不到原值。","analysisMd":"插入时记录的哈希值不会随对象变化而更新。建议让参与 equals 和 hashCode 的字段保持不可变。"}'),('map','en','{"title":"Can a HashMap key change?","promptMd":"What happens if the hash code changes after insertion?","answerMd":"Even looking up the same object can fail.","analysisMd":"The stored hash does not change with the object. Keep fields used by equals and hashCode immutable."}');
--changeset interviews:2
create table assets(id text primary key, encoded text not null);
--changeset interviews:3
insert into questions values('sample-cpp','sample-cpp','sample-cpp','{"categorySlugs": ["cpp"], "topics": [{"translations": {"zh-CN": {"name": "RAII"}, "en": {"name": "RAII"}}}]}','PUBLISHED');
insert into membership values('sample-cpp','cpp');
insert into translations values('sample-cpp','zh-CN','{"title": "如何用 RAII 管理锁？", "promptMd": "异常从临界区抛出时，怎样保证互斥锁释放？", "answerMd": "用局部 std::lock_guard 持有互斥锁。", "analysisMd": "构造时加锁，离开作用域时析构解锁。异常导致栈展开时也会析构已构造的局部对象。"}');
insert into translations values('sample-cpp','en','{"title": "How does RAII manage a lock?", "promptMd": "How can a mutex be released if a critical section throws?", "answerMd": "Use a local std::lock_guard.", "analysisMd": "Construction acquires the mutex. The destructor releases it on scope exit, including stack unwinding."}');
insert into questions values('sample-spring','sample-spring','sample-spring','{"categorySlugs": ["spring"], "topics": [{"translations": {"zh-CN": {"name": "事务代理"}, "en": {"name": "Transaction proxies"}}}]}','PUBLISHED');
insert into membership values('sample-spring','spring');
insert into translations values('sample-spring','zh-CN','{"title": "同类调用为什么可能绕过事务？", "promptMd": "在 Spring 默认代理模式下，直接调用 this.save() 会触发 save 上的事务注解吗？", "answerMd": "不会通过代理触发新的事务拦截。", "analysisMd": "调用目标是当前对象，代理没有机会应用传播规则。可将操作移到独立 Bean 并通过代理调用。已有事务仍可能生效。"}');
insert into translations values('sample-spring','en','{"title": "Why can self-invocation bypass transaction advice?", "promptMd": "Does this.save() apply the transaction annotation on save in Spring proxy mode?", "answerMd": "It does not trigger new transaction advice.", "analysisMd": "The call targets the current instance directly. Move the operation to a separate proxied bean to apply propagation rules. An existing transaction may still be active."}');
insert into questions values('sample-cloud','sample-cloud','sample-cloud','{"categorySlugs": ["cloud"], "topics": [{"translations": {"zh-CN": {"name": "幂等性"}, "en": {"name": "Idempotency"}}}]}','PUBLISHED');
insert into membership values('sample-cloud','cloud');
insert into translations values('sample-cloud','zh-CN','{"title": "重试如何避免重复创建订单？", "promptMd": "创建请求超时后，客户端如何安全重试？", "answerMd": "重试时复用同一幂等键，服务端按用户和键去重。", "analysisMd": "对键建立唯一约束，并在同一事务内保存订单与结果。相同请求返回已有结果，键相同但请求不同则报冲突。"}');
insert into translations values('sample-cloud','en','{"title": "How can retries avoid duplicate orders?", "promptMd": "A create request timed out. How can the client safely retry?", "answerMd": "Reuse an idempotency key scoped to the user.", "analysisMd": "Enforce uniqueness and persist the order and result atomically. Replay the original result for identical input and reject conflicting input."}');
insert into questions values('sample-container','sample-container','sample-container','{"categorySlugs": ["container"], "topics": [{"translations": {"zh-CN": {"name": "持久化"}, "en": {"name": "Persistence"}}}]}','PUBLISHED');
insert into membership values('sample-container','container');
insert into translations values('sample-container','zh-CN','{"title": "容器重建后数据还在吗？", "promptMd": "数据库文件只在容器可写层中，删除并重建容器会怎样？", "answerMd": "原可写层随容器删除，应将数据目录挂载到持久卷。", "analysisMd": "重启同一容器与删除重建不同。新容器需重新挂载同一个卷，卷本身仍需要备份。"}');
insert into translations values('sample-container','en','{"title": "Does data survive container replacement?", "promptMd": "What happens to database files held only in the writable layer when a container is removed?", "answerMd": "The layer is deleted. Mount a persistent volume for the database directory.", "analysisMd": "Restarting a container differs from replacing it. Attach the same volume to the replacement and back up that volume separately."}');
insert into questions values('sample-leetcode','sample-leetcode','lc/two-sum','{"categorySlugs": ["leetcode"], "topics": [{"translations": {"zh-CN": {"name": "哈希表"}, "en": {"name": "Hash table"}}}], "leetcodeUrl": "https://leetcode.com/problems/two-sum/", "solutions": [{"programmingLanguage": "Python", "timeComplexity": "O(n)", "spaceComplexity": "O(n)", "code": "def two_sum(nums, target):\n    seen = {}\n    for i, x in enumerate(nums):\n        if target - x in seen:\n            return [seen[target - x], i]\n        seen[x] = i"}]}','PUBLISHED');
insert into membership values('sample-leetcode','leetcode');
insert into translations values('sample-leetcode','zh-CN','{"title": "两数之和", "promptMd": "给定整数数组和目标值，返回两个不同位置，使对应元素之和等于目标值。假设恰有一组解。", "answerMd": "遍历数组，在已看过的值中查找目标值与当前值的差。", "analysisMd": "先查询后插入可避免重复使用当前位置。对于 [3,3] 和目标 6，第二次查询能找到下标 0。平均时间 O(n)，空间 O(n)。"}');
insert into translations values('sample-leetcode','en','{"title": "Two Sum", "promptMd": "Find two distinct indices whose values sum to the target. Assume exactly one solution.", "answerMd": "Look for the complement in a map of previously visited values.", "analysisMd": "Query before inserting to avoid using an index twice. For [3,3] and target 6, the second lookup finds index 0. Expected time and extra space are O(n)."}');
--changeset interviews:4
update questions set content='{"categorySlugs": ["leetcode"], "topics": [{"translations": {"zh-CN": {"name": "哈希表"}, "en": {"name": "Hash table"}}}], "leetcodeUrl": "https://leetcode.com/problems/two-sum/", "solutions": [{"programmingLanguage": "Python", "timeComplexity": "O(n)", "spaceComplexity": "O(n)", "code": "def two_sum(nums, target):\n    seen = {}\n    for i, x in enumerate(nums):\n        if target - x in seen:\n            return [seen[target - x], i]\n        seen[x] = i"}, {"programmingLanguage": "C++", "timeComplexity": "O(n)", "spaceComplexity": "O(n)", "code": "#include <unordered_map>\n#include <vector>\n\nclass Solution {\npublic:\n    std::vector<int> twoSum(std::vector<int>& nums, int target) {\n        std::unordered_map<int, int> seen;\n        for (int i = 0; i < static_cast<int>(nums.size()); ++i) {\n            auto it = seen.find(target - nums[i]);\n            if (it != seen.end()) {\n                return {it->second, i};\n            }\n            seen[nums[i]] = i;\n        }\n        return {};\n    }\n};"}]}' where id='sample-leetcode' and content='{"categorySlugs": ["leetcode"], "topics": [{"translations": {"zh-CN": {"name": "哈希表"}, "en": {"name": "Hash table"}}}], "leetcodeUrl": "https://leetcode.com/problems/two-sum/", "solutions": [{"programmingLanguage": "Python", "timeComplexity": "O(n)", "spaceComplexity": "O(n)", "code": "def two_sum(nums, target):\n    seen = {}\n    for i, x in enumerate(nums):\n        if target - x in seen:\n            return [seen[target - x], i]\n        seen[x] = i"}]}';
--changeset interviews:5
alter table questions add column revision integer not null default 1;
alter table agent_keys add column maintenance integer not null default 0;
create table question_changes(id text primary key, question_id text unique references questions(id), payload text not null);
--changeset interviews:6
create table question_exclusions(
  email text not null references users(email) on delete cascade,
  question_id text not null references questions(id) on delete cascade,
  primary key(email,question_id)
);
update questions set content='{"difficulty":"EASY",' || substr(content,2),revision=revision+1
where id in ('sample-container','sample-leetcode','sample-cpp') and content not like '%"difficulty"%';
update questions set content='{"difficulty":"MEDIUM",' || substr(content,2),revision=revision+1
where id in ('map','sample-spring','sample-cloud') and content not like '%"difficulty"%';
--changeset interviews:7
create table subcategories(
  parent text not null references categories(slug),
  slug text not null,
  labels text not null,
  primary key(parent,slug)
);
insert into subcategories select slug,'general','{"zh-CN":"综合","en":"General"}' from categories;
insert into subcategories values
('java','collections','{"zh-CN":"集合框架","en":"Collections"}'),
('java','concurrency','{"zh-CN":"并发编程","en":"Concurrency"}'),
('cpp','raii','{"zh-CN":"资源管理与 RAII","en":"Resource management and RAII"}'),
('cpp','stl','{"zh-CN":"标准模板库","en":"STL"}'),
('spring','transactions','{"zh-CN":"事务管理","en":"Transactions"}'),
('spring','ioc','{"zh-CN":"控制反转","en":"Inversion of control"}'),
('cloud','reliability','{"zh-CN":"可靠性设计","en":"Reliability"}'),
('cloud','aws','{"zh-CN":"AWS","en":"AWS"}'),
('cloud','azure','{"zh-CN":"Azure","en":"Azure"}'),
('cloud','gcp','{"zh-CN":"GCP","en":"GCP"}'),
('container','storage','{"zh-CN":"存储与持久化","en":"Storage and persistence"}'),
('container','networking','{"zh-CN":"容器网络","en":"Networking"}'),
('leetcode','hash-table','{"zh-CN":"哈希表","en":"Hash table"}'),
('leetcode','dynamic-programming','{"zh-CN":"动态规划","en":"Dynamic programming"}');
create table membership_v2(
  question_id text not null references questions(id),
  slug text not null references categories(slug),
  child text not null default 'general',
  primary key(question_id,slug),
  foreign key(slug,child) references subcategories(parent,slug)
);
insert into membership_v2 select question_id,slug,case slug || '/' || question_id
  when 'java/map' then 'collections'
  when 'cpp/sample-cpp' then 'raii'
  when 'spring/sample-spring' then 'transactions'
  when 'cloud/sample-cloud' then 'reliability'
  when 'container/sample-container' then 'storage'
  when 'leetcode/sample-leetcode' then 'hash-table'
  else 'general' end from membership;
drop table membership;
alter table membership_v2 rename to membership;
create index category_questions on membership(slug,child,question_id);
--changeset interviews:8
insert into subcategories values
('cpp','templates','{"zh-CN":"模板与类型推导","en":"Templates and type deduction"}'),
('cpp','concurrency','{"zh-CN":"并发与内存模型","en":"Concurrency and memory model"}'),
('cpp','lifetime','{"zh-CN":"对象生命周期与内存","en":"Object lifetime and memory"}'),
('cpp','algorithms','{"zh-CN":"标准算法","en":"Standard algorithms"}'),
('cpp','polymorphism','{"zh-CN":"继承与多态","en":"Inheritance and polymorphism"}'),
('cpp','coroutines','{"zh-CN":"协程","en":"Coroutines"}'),
('cpp','lambda','{"zh-CN":"Lambda 与捕获","en":"Lambdas and captures"}'),
('cpp','move','{"zh-CN":"复制、移动与转发","en":"Copy, move and forwarding"}');
-- Match legacy external IDs only. Preserve manual placements and pending reviews.
create temporary table cpp_placements(question_id text primary key,child text not null);
insert into cpp_placements
select q.id,case
  when q.external_id in ('cpp/array-decay','cpp/auto-const','cpp/decltype-member','cpp/empty-fold','cpp/mixed-deduction','cpp/dependent-base','cpp/list-deduce','cpp/requires-simple','cpp/subsume','cpp/constexpr-branch','cpp/sfinae-body','cpp/requires-noexcept') then 'templates'
  when q.external_id in ('cpp/tls','cpp/detach-life','cpp/wait-lock','cpp/timeout-loop','cpp/aba','cpp/lock-order','cpp/lost-update','cpp/volatile-stop','cpp/weak-cas','cpp/publication','cpp/wait-loop','cpp/joinable','cpp/cas-fail','cpp/pool-worker') then 'concurrency'
  when q.external_id in ('cpp/cycle','cpp/commit-swap','cpp/alias-owner','cpp/two-blocks','cpp/unwind','cpp/exclusive') then 'raii'
  when q.external_id in ('cpp/bind-ref','cpp/transparent','cpp/storage-life','cpp/member-order','cpp/local-static','cpp/stack-return','cpp/aligned-slot','cpp/cast-const') then 'lifetime'
  when q.external_id in ('cpp/throwing-move','cpp/reserve-linear','cpp/hash-equality','cpp/reserve-size','cpp/erase-loop','cpp/lru','cpp/vector-growth','cpp/rehash') then 'stl'
  when q.external_id in ('cpp/build-heap','cpp/multiset-intersection','cpp/sum-type','cpp/lower-cost','cpp/heap-pop','cpp/overlap-copy','cpp/select-k','cpp/remove-tail','cpp/partition-search','cpp/find-end','cpp/rotate','cpp/stable-part','cpp/sort-order','cpp/stable-merge','cpp/minmax-tie','cpp/nan-sort','cpp/unique-runs','cpp/reduce-order') then 'algorithms'
  when q.external_id in ('cpp/override-check','cpp/slicing','cpp/ctor-dispatch','cpp/virtual-delete','cpp/diamond','cpp/vtable') then 'polymorphism'
  when q.external_id in ('cpp/final-resume','cpp/await-race','cpp/await-ready','cpp/coro-borrow') then 'coroutines'
  when q.external_id in ('cpp/init-capture','cpp/capture-this','cpp/mutable-lambda','cpp/lambda-id') then 'lambda'
  when q.external_id in ('cpp/forward-wrapper','cpp/five-rule','cpp/zero-rule','cpp/moved-state','cpp/move-cast') then 'move'
  else 'general' end
from questions q join membership m on m.question_id=q.id
where m.slug='cpp' and m.child='general' and q.status='PUBLISHED'
  and not exists(select 1 from question_changes c where c.question_id=q.id);
update membership set child=(select p.child from cpp_placements p where p.question_id=membership.question_id)
where slug='cpp' and question_id in (select question_id from cpp_placements where child<>'general');
update questions set revision=revision+1 where id in (select question_id from cpp_placements where child<>'general');
drop table cpp_placements;

--changeset interviews:reading-position
create table reading_position(
 email text references users(email) on delete cascade,
 slug text references categories(slug) on delete cascade,
 question_id text not null references questions(id) on delete cascade,
 primary key(email,slug)
);
