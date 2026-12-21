#!/usr/bin/env python3
"""从网易式神数据接口的 JSON 重新生成：
  * app/src/main/java/com/gukashare/pajlog/parse/Heroes.kt   （ID → 名称，供英雄/Ban 显示）
  * app/src/main/assets/hero_details.json                    （式神详情：定位/属性/技能/装备/加点等，供点击查看）

用法：
  1. 下载 https://comp-sync.webapp.163.com/g78_hero/free_convey 保存为 free_convey.json
  2. python scripts/update-heroes.py free_convey.json

只使用原始 JSON 的字段；不会上传任何内容。GitHub Actions（.github/workflows/hero-names.yml）
每周自动执行本脚本并校验/提交变化。
"""
import io
import json
import re
import sys
from pathlib import Path

if len(sys.argv) < 2:
    print(__doc__)
    sys.exit(1)

src = Path(sys.argv[1])
root = Path(__file__).resolve().parent.parent
dst = root / 'app/src/main/java/com/gukashare/pajlog/parse/Heroes.kt'
details_dst = root / 'app/src/main/assets/hero_details.json'
SOURCE_URL = 'https://comp-sync.webapp.163.com/g78_hero/free_convey'

j = json.loads(src.read_text(encoding='utf-8'))
data = j['data']
pairs = sorted((int(obj['式神ID']), str(obj.get('式神名称') or nm)) for nm, obj in data.items())
assert len(pairs) == len({h for h, _ in pairs}), 'duplicate hero ids'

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
            'desc': clean_text(s.get('技能描述') or ''),
        }
        growth = s.get('技能成长')
        if isinstance(growth, dict) and growth:
            skill['growth'] = clean_deep(growth)
        skills.append(skill)

    skins = []
    for sk in (o.get('皮肤') or []):
        if isinstance(sk, dict) and sk.get('皮肤名称'):
            skins.append(clean_text(str(sk['皮肤名称'])))

    heroes[str(hid)] = {
        'id': hid,
        'name': name,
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
        'bio': clean_text(o.get('式神传记') or ''),
        'guide': clean_text(o.get('式神攻略') or ''),
        'skins': skins,
    }

out = {'source': SOURCE_URL, 'count': len(heroes), 'heroes': heroes}
details_dst.parent.mkdir(parents=True, exist_ok=True)
details_dst.write_text(json.dumps(out, ensure_ascii=False, sort_keys=True, separators=(',', ':')), encoding='utf-8', newline='\n')
print(f'wrote {dst} ({len(pairs)} heroes)')
print(f'wrote {details_dst} ({details_dst.stat().st_size} bytes, {len(heroes)} heroes)')
