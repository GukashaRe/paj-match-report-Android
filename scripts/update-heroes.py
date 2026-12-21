#!/usr/bin/env python3
"""从网易式神数据接口的 JSON 重新生成：
  * app/src/main/java/com/gukashare/pajlog/parse/Heroes.kt   （ID → 名称，供英雄/Ban 显示）
  * app/src/main/assets/hero_details.json                    （式神详情：定位/属性/技能/装备/加点/图片 URL 等，供点击查看）

用法：
  1. 下载 https://comp-sync.webapp.163.com/g78_hero/free_convey 保存为 free_convey.json
  2. 下载 https://comp-sync.webapp.163.com/g78_pics/api? 保存为 g78_pics.json
  3. 下载 https://comp-sync.webapp.163.com/g78_mantra/free_convey? 保存为 g78_mantra.json
  4. 下载 https://comp-sync.webapp.163.com/g78_talent/free_convey? 保存为 g78_talent.json
  5. python scripts/update-heroes.py free_convey.json g78_pics.json g78_mantra.json g78_talent.json

`g78_pics` 的 `path_dict` 把资源相对路径映射为 CDN 图片 URL：
  式神卡片（大头照/立绘）、式神头像、技能图标（图标路径）、皮肤全身像/头像（皮肤预览图）、
  灵咒图标与灵咒预览图、阴阳术图标。
`g78_mantra` 提供灵咒 ID → 名称 / 冷却 / 解锁等级 / 技能描述 / 图标 / 预览图。
`g78_talent` 提供阴阳术 ID → 名称 / 说明 / 图标（说明保留官方颜色标记）。
只使用原始 JSON 的字段；不会上传任何内容。GitHub Actions（.github/workflows/hero-names.yml）
每周自动执行本脚本并校验/提交变化。
"""
import io
import json
import re
import sys
from pathlib import Path

if len(sys.argv) < 5:
    print(__doc__)
    sys.exit(1)

src = Path(sys.argv[1])
pics_src = Path(sys.argv[2])
mantra_src = Path(sys.argv[3])
talent_src = Path(sys.argv[4])
root = Path(__file__).resolve().parent.parent
dst = root / 'app/src/main/java/com/gukashare/pajlog/parse/Heroes.kt'
details_dst = root / 'app/src/main/assets/hero_details.json'
SOURCE_URL = 'https://comp-sync.webapp.163.com/g78_hero/free_convey'
PICS_URL = 'https://comp-sync.webapp.163.com/g78_pics/api?'
MANTRA_URL = 'https://comp-sync.webapp.163.com/g78_mantra/free_convey?'
TALENT_URL = 'https://comp-sync.webapp.163.com/g78_talent/free_convey?'

j = json.loads(src.read_text(encoding='utf-8'))
data = j['data']
pairs = sorted((int(obj['式神ID']), str(obj.get('式神名称') or nm)) for nm, obj in data.items())
assert len(pairs) == len({h for h, _ in pairs}), 'duplicate hero ids'

pics = json.loads(pics_src.read_text(encoding='utf-8'))
path_dict = pics.get('path_dict')
assert isinstance(path_dict, dict) and len(path_dict) > 1000, 'unexpected g78_pics payload (missing path_dict)'

mantra_payload = json.loads(mantra_src.read_text(encoding='utf-8'))
mantra_data = mantra_payload.get('data')
assert isinstance(mantra_data, dict) and len(mantra_data) >= 10, 'unexpected g78_mantra payload (missing data)'

talent_payload = json.loads(talent_src.read_text(encoding='utf-8'))
talent_data = talent_payload.get('data')
assert isinstance(talent_data, dict) and len(talent_data) >= 50, 'unexpected g78_talent payload (missing data)'


def image_url(path):
    """资源相对路径 → CDN URL；没映射到或不是 http(s) 返回空字符串。"""
    if not isinstance(path, str) or not path:
        return ''
    u = path_dict.get(path) or path_dict.get(path.lstrip('/')) or path_dict.get('/' + path.lstrip('/'))
    return u if isinstance(u, str) and u.startswith(('http://', 'https://')) else ''


def first_image(*paths):
    for p in paths:
        u = image_url(p)
        if u:
            return u
    return ''

# ───────────────────────── Heroes.kt（只含 ID→名称） ─────────────────────────

lines = [
    'package com.gukashare.pajlog.parse',
    '',
    '/**',
    ' * 式神 ID → 中文名称 的离线映射（游戏日志里的 hero_id 就是这套数字）。',
    ' *',
    ' * 数据来源：网易官方式神数据接口',
    ' *   https://comp-sync.webapp.163.com/g78_hero/free_convey',
    ' * 只取 JSON 里每个式神对象的 `式神ID` 与 `式神名称` 两个字段，',
    f' * 共 {len(pairs)} 位式神（式神ID {pairs[0][0]}–{pairs[-1][0]}）。不依赖网络，运行时只是查表。',
    ' *',
    ' * 若将来游戏新增式神导致 ID 查不到：界面会退回显示原始数字 ID；',
    ' * 可用 scripts/update-heroes.py 从上面的接口重新生成本文件。',
    ' * 该数据仅用于游戏内容展示（英雄/Ban 名称），版权归网易所有。',
    ' */',
    'object HeroNames {',
    '',
    '    private val NAMES: Map<Int, String> = mapOf(',
]
for hid, name in pairs:
    lines.append(f'        {hid} to {json.dumps(name, ensure_ascii=False)},')
lines += [
    '    )',
    '',
    '    /** 式神数量（自检数据完整性） */',
    '    val size: Int get() = NAMES.size',
    '',
    '    /** 式神 ID → 名称；未知或非数字返回 null */',
    '    fun name(id: String?): String? = id?.trim()?.toIntOrNull()?.let { NAMES[it] }',
    '',
    '    /** 报表/卡片用：优先「中文名（ID）」，未知则原样显示数字，空显示 — */',
    '    fun display(id: String?): String {',
    '        if (id.isNullOrBlank()) return "—"',
    '        val n = name(id)',
    '        return if (n != null) "$n（$id）" else id',
    '    }',
    '',
    '    /** 紧凑显示（如 Ban 列表）：只返回中文名，未知则原数字 */',
    '    fun short(id: String?): String = name(id) ?: (id?.takeIf { it.isNotBlank() } ?: "—")',
    '}',
    '',
]
dst.write_text('\n'.join(lines), encoding='utf-8', newline='\n')

# ───────────────────────── hero_details.json（式神详情资产） ─────────────────────────

COLOR_RE = re.compile(r'#c[0-9a-fA-F]{6}\[([^\]]*)\]')


def clean_text(v):
    """去掉官方文本里的颜色/换行标记，保留可读文字。"""
    if not isinstance(v, str):
        return ''
    s = COLOR_RE.sub(r'\1', v)
    s = s.replace('#r', '\n').replace('#n', '')
    s = re.sub(r'#c[0-9a-fA-F]{6}', '', s)
    return s.strip()


def clean_deep(v):
    """递归清理字符串里的颜色标记（技能成长数组里也偶尔带）。"""
    if isinstance(v, str):
        return clean_text(v)
    if isinstance(v, list):
        return [clean_deep(x) for x in v]
    if isinstance(v, dict):
        return {k: clean_deep(x) for k, x in v.items()}
    return v


def clean_growth(g):
    """过滤技能成长里无法解析的模板占位符（如 {damage[1].base} / {buff[0].attr[0].value}）。

    官方数据里有些成长项只给了模板引用，无法仅凭本数据得到数值；直接不展示这些项，
    避免界面出现奇怪的 `{...}`。保留其它数值，并原样保留颜色标记供客户端渲染。
    """
    if not isinstance(g, dict):
        return {}
    out = {}
    for k, v in g.items():
        if not isinstance(k, str) or k.strip().lower() in ('', 'null', 'none'):
            continue
        if isinstance(v, list):
            vals = [x for x in v if not (isinstance(x, str) and ('{' in x or '}' in x))]
            if vals and any(x is not None for x in vals):
                out[k] = vals
        else:
            out[k] = v
    return out


PLACEHOLDER_RE = re.compile(r'\{[^{}]*\}')


def clean_description(v):
    """保留颜色标记，但把官方未解析的模板占位符换成 ?（目前只影响铃彦姬的一个技能描述）。"""
    return PLACEHOLDER_RE.sub('?', str(v or '')).strip()


SKILL_ORDER = ['天生被动', '一技能', '二技能', '三技能', '四技能']

heroes = {}
for nm, o in data.items():
    hid = int(o['式神ID'])
    name = str(o.get('式神名称') or nm)
    raw_skills = o.get('式神技能') or {}
    if not isinstance(raw_skills, dict):
        raw_skills = {}
    ordered = [k for k in SKILL_ORDER if k in raw_skills] + [k for k in raw_skills if k not in SKILL_ORDER]
    skills = []
    for k in ordered:
        s = raw_skills.get(k)
        if not isinstance(s, dict):
            continue
        skill = {
            'kind': k,
            'name': str(s.get('技能名称') or ''),
            # 技能缩略图：官方图标路径 → g78_pics.path_dict → CDN URL
            'icon': first_image(s.get('图标路径')),
            # 保留官方颜色标记（#cRRGGBB[...] / #cRRGGBB… #n / #r），
            # 由客户端 HeroMarkup 渲染成彩色文字（法术伤害紫、物理伤害红等）。
            'desc': clean_description(s.get('技能描述') or ''),
        }
        growth = s.get('技能成长')
        if isinstance(growth, dict) and growth:
            cleaned_growth = clean_growth(growth)
            if cleaned_growth:
                skill['growth'] = cleaned_growth
        skills.append(skill)

    skins = []
    for sk in (o.get('皮肤') or []):
        if not isinstance(sk, dict):
            continue
        skin_name = clean_text(str(sk.get('皮肤名称') or ''))
        if not skin_name:
            continue
        skins.append({
            'id': str(sk.get('皮肤ID') or ''),
            'name': skin_name,
            # 预览大图：优先「皮肤全身像」，没有映射时用新版全身像/头像兜底
            'image': first_image(sk.get('皮肤全身像'), sk.get('皮肤全身像_新'), sk.get('皮肤头像_新'), sk.get('皮肤头像')),
            # 列表缩略图：优先新版头像，其次头像/全身像
            'thumb': first_image(sk.get('皮肤头像_新'), sk.get('皮肤头像'), sk.get('皮肤全身像'), sk.get('皮肤全身像_新')),
        })

    heroes[str(hid)] = {
        'id': hid,
        'name': name,
        'images': {
            'card': first_image(o.get('式神卡片_新'), o.get('式神卡片')),
            'full': first_image(o.get('式神全身像_新'), o.get('式神全身像')),
            'avatar': first_image(o.get('式神圆头像_新'), o.get('式神圆头像')),
        },
        'roles': [str(x) for x in (o.get('式神定位') or [])],
        'lane': str(o.get('推荐分路') or ''),
        'tags': str(o.get('式神标签') or ''),
        'score': o.get('评分') or {},
        'cv': [str(x) for x in (o.get('cv名字') or [])],
        'base': o.get('式神基础属性') or {},
        'growth': o.get('式神属性成长') or {},
        'skills': skills,
        'addOrder': o.get('推荐加点顺序') or [],
        'firstFive': o.get('前五级推荐加点') or [],
        'addPriority': o.get('推荐加点优先级') or [],
        'spirits': o.get('推荐灵咒') or [],
        'onmyoji': o.get('推荐阴阳术') or [],
        'equip': clean_deep(o.get('推荐装备') or {}),
        # 保留原始标记（#r 等由客户端渲染成换行）；传记/攻略无颜色标记。
        'bio': str(o.get('式神传记') or ''),
        'guide': str(o.get('式神攻略') or ''),
        'skins': skins,
    }

# ───────────────────────── 灵咒（g78_mantra） ─────────────────────────
mantras = {}
for key, m in sorted(mantra_data.items(), key=lambda kv: int(kv[0])):
    if not isinstance(m, dict):
        continue
    mid = str(m.get('灵咒ID') or key)
    mname = str(m.get('灵咒名称') or '').strip()
    if not mname:
        continue
    mantras[mid] = {
        'id': mid,
        'name': mname,
        'cooldown': m.get('技能冷却'),
        'unlockLevel': m.get('解锁等级'),
        'description': clean_description(m.get('灵咒技能描述') or ''),
        'icon': image_url(m.get('图标路径')),
        'preview': image_url(m.get('预览图片路径')),
    }

missing_mantras = sorted({str(mid) for o in data.values() for mid in (o.get('推荐灵咒') or []) if str(mid) not in mantras})
assert not missing_mantras, f'mantra ids recommended by heroes missing from g78_mantra: {missing_mantras}'

# ───────────────────────── 阴阳术（g78_talent） ─────────────────────────
talents = {}
for key, t in sorted(talent_data.items(), key=lambda kv: int(kv[0])):
    if not isinstance(t, dict):
        continue
    tid = str(t.get('阴阳术ID') or key)
    tname = str(t.get('阴阳术名称') or '').strip()
    if not tname:
        continue
    talents[tid] = {
        'id': tid,
        'name': tname,
        'description': clean_description(t.get('阴阳术说明') or ''),
        'icon': image_url(t.get('图标路径')),
    }

# 0 是官方数据表示“空槽位”的占位，不算缺失；其余推荐阴阳术 ID 必须全部可解析
missing_talents = sorted({
    str(tid)
    for o in data.values()
    for tid in (o.get('推荐阴阳术') or [])
    if int(tid) != 0 and str(tid) not in talents
})
assert not missing_talents, f'talent ids recommended by heroes missing from g78_talent: {missing_talents}'

out = {
    'source': SOURCE_URL,
    'picsSource': PICS_URL,
    'mantraSource': MANTRA_URL,
    'talentSource': TALENT_URL,
    'count': len(heroes),
    'heroes': heroes,
    'mantras': mantras,
    'talents': talents,
}
details_dst.parent.mkdir(parents=True, exist_ok=True)
details_dst.write_text(json.dumps(out, ensure_ascii=False, sort_keys=True, separators=(',', ':')), encoding='utf-8', newline='\n')
with_card = sum(1 for h in heroes.values() if h['images']['card'])
skill_total = sum(len(h['skills']) for h in heroes.values())
skill_icons = sum(1 for h in heroes.values() for s in h['skills'] if s.get('icon'))
skin_total = sum(len(h['skins']) for h in heroes.values())
skin_images = sum(1 for h in heroes.values() for s in h['skins'] if s.get('image') or s.get('thumb'))
mantra_icons = sum(1 for m in mantras.values() if m.get('icon'))
mantra_previews = sum(1 for m in mantras.values() if m.get('preview'))
print(f'wrote {dst} ({len(pairs)} heroes)')
print(f'wrote {details_dst} ({details_dst.stat().st_size} bytes, {len(heroes)} heroes; '
      f'cards {with_card}, skill icons {skill_icons}/{skill_total}, skin images {skin_images}/{skin_total}; '
      f'mantras {len(mantras)}, mantra icons {mantra_icons}/{len(mantras)}, previews {mantra_previews}; '
      f'talents {len(talents)})')
