<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>党建部科室月计划和总结</title>
    <link rel="stylesheet" href="<%=request.getContextPath()%>/static/pb-modern/officemonthly/monthly.css?v=20261216b">
</head>
<body class="pb-office-monthly" data-base="<%=request.getContextPath()%>/platform/avicit/pb/officemonthly/officeMonthlyController/">
<header class="om-head">
    <svg class="om-ribbon" viewBox="0 0 780 112" preserveAspectRatio="none" aria-hidden="true">
        <defs>
            <linearGradient id="om-ink">
                <stop stop-color="#B4232D" stop-opacity="0"/>
                <stop offset="1" stop-color="#B4232D" stop-opacity=".12"/>
            </linearGradient>
        </defs>
        <path d="M0 112C275 28 435 190 780 6V112Z" fill="url(#om-ink)"/>
        <path d="M75 112C354 62 467 161 780 51V112Z" fill="url(#om-ink)"/>
        <path d="M218 112Q522 113 780 82V112Z" fill="white" opacity=".62"/>
        <path d="M42 112C251 55 491 163 780 69" fill="none" stroke="#fff" stroke-width="2"/>
    </svg>
    <div class="om-wrap">
        <div class="om-bar">
            <h1><svg viewBox="0 0 40 40" aria-hidden="true">
                <rect x="1" y="1" width="38" height="38" rx="10" fill="#B4232D"/>
                <path d="M10 11h16l4 4v14H10z" fill="none" stroke="#fff" stroke-width="1.7" stroke-linejoin="round"/>
                <path d="M15 8v6m9-6v6m-9 8 3 3 7-7" fill="none" stroke="#fff" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"/>
            </svg>党建部科室月计划和总结</h1>
            <div class="om-controls">
                <select id="om-office" aria-label="科室"></select>
                <div class="om-period">
                    <button data-act="prev" aria-label="上个月">‹</button>
                    <input id="om-month" type="month" aria-label="计划月份">
                    <button data-act="next" aria-label="下个月">›</button>
                </div>
            </div>
        </div>
        <nav aria-label="功能导航">
            <button data-view="mine">我的工作</button>
            <button data-view="plan">科室月计划</button>
            <button data-view="summary">科室月总结</button>
            <button data-view="closing">月底填报</button>
        </nav>
    </div>
</header>
<main class="om-wrap" id="om-main">
    <div class="om-empty" role="status">正在读取月计划…</div>
</main>
<dialog id="om-drawer" aria-labelledby="om-heading"></dialog>
<div id="om-notice" role="status" hidden></div>
<script src="<%=request.getContextPath()%>/static/pb-modern/officemonthly/monthly.js?v=20261216c"></script>
</body>
</html>
