/* 系列文導覽 series-guide：閱讀進度（只存在讀者自己的瀏覽器） */
(function () {
  "use strict";

  var KEY = "series-guide:v1";

  function load() {
    try {
      var raw = window.localStorage.getItem(KEY);
      var data = raw ? JSON.parse(raw) : null;
      if (data && typeof data === "object" && data.series) return data;
    } catch (e) { /* ignore */ }
    return { series: {} };
  }

  function save(data) {
    try {
      window.localStorage.setItem(KEY, JSON.stringify(data));
    } catch (e) { /* ignore */ }
  }

  function entry(data, name) {
    var s = data.series[name];
    if (!s || typeof s !== "object") {
      s = data.series[name] = { read: [], last: null, lastTime: 0 };
    }
    if (!Array.isArray(s.read)) s.read = [];
    return s;
  }

  function boxes() {
    return Array.prototype.slice.call(
      document.querySelectorAll('.sg-box[data-sg-series][data-sg-progress="true"]')
    );
  }

  function render() {
    var data = load();
    boxes().forEach(function (box) {
      var name = box.getAttribute("data-sg-series");
      var s = data.series[name] || { read: [], last: null };
      var items = box.querySelectorAll(".sg-item[data-sg-post]");
      var posts = [];
      var readCount = 0;
      Array.prototype.forEach.call(items, function (li) {
        var post = li.getAttribute("data-sg-post");
        posts.push(post);
        var isRead = s.read.indexOf(post) !== -1;
        if (isRead) readCount++;
        li.classList.toggle("sg-read", isRead);
      });

      var total = parseInt(box.getAttribute("data-sg-total"), 10) || posts.length;
      if (!posts.length) {
        readCount = s.read.length;
      }
      if (readCount > total) readCount = total;

      var text = box.querySelector(".sg-progress-text");
      if (text) {
        text.textContent = readCount > 0
          ? (readCount >= total ? "· 已全部讀完 🎉" : "· 已讀 " + readCount + " / " + total)
          : "";
      }
      var bar = box.querySelector(".sg-progress");
      if (bar) {
        bar.hidden = readCount === 0;
        var inner = bar.querySelector(".sg-progress-bar");
        if (inner) inner.style.width = (total ? (readCount / total) * 100 : 0) + "%";
      }

      var resume = box.querySelector(".sg-resume");
      if (resume) renderResume(resume, box, name, s, posts, readCount);
    });
  }

  function linkOf(box, post) {
    var li = box.querySelector('.sg-item[data-sg-post="' + cssEscape(post) + '"]');
    if (!li) return null;
    var a = li.querySelector("a.sg-link");
    var title = li.querySelector(".sg-link");
    return { href: a ? a.getAttribute("href") : null, title: title ? title.textContent : post };
  }

  function renderResume(resume, box, name, s, posts, readCount) {
    resume.textContent = "";
    if (readCount === 0 && !s.last) {
      resume.hidden = true;
      return;
    }
    var nextUnread = null;
    var lastIdx = s.last ? posts.indexOf(s.last) : -1;
    for (var i = 0; i < posts.length; i++) {
      var idx = (lastIdx + i + 1) % posts.length;
      if (lastIdx === -1) idx = i;
      if (s.read.indexOf(posts[idx]) === -1) { nextUnread = posts[idx]; break; }
    }
    var left = document.createElement("span");
    var target = nextUnread ? linkOf(box, nextUnread) : null;
    if (target && target.href) {
      left.appendChild(document.createTextNode("繼續閱讀："));
      var a = document.createElement("a");
      a.href = target.href;
      a.textContent = "第 " + (posts.indexOf(nextUnread) + 1) + " 集 " + target.title;
      left.appendChild(a);
    } else if (!nextUnread) {
      left.textContent = "這個系列你已經全部讀完了！";
    }
    var reset = document.createElement("button");
    reset.type = "button";
    reset.className = "sg-reset";
    reset.textContent = "清除進度";
    reset.addEventListener("click", function () {
      if (!window.confirm("確定要清除「" + name + "」的閱讀進度嗎？")) return;
      var data = load();
      delete data.series[name];
      save(data);
      render();
    });
    resume.appendChild(left);
    resume.appendChild(reset);
    resume.hidden = false;
  }

  function cssEscape(value) {
    if (window.CSS && window.CSS.escape) return window.CSS.escape(value);
    return String(value).replace(/["\\]/g, "\\$&");
  }

  function markRead(series, post) {
    var data = load();
    var s = entry(data, series);
    if (s.read.indexOf(post) === -1) s.read.push(post);
    s.last = post;
    s.lastTime = Date.now();
    save(data);
    render();
  }

  function markVisited(series, post) {
    var data = load();
    var s = entry(data, series);
    s.last = post;
    s.lastTime = Date.now();
    save(data);
  }

  function trackCurrentPost() {
    var box = document.querySelector('.sg-box[data-sg-current][data-sg-progress="true"]');
    if (!box) return;
    var series = box.getAttribute("data-sg-series");
    var post = box.getAttribute("data-sg-current");
    markVisited(series, post);

    var done = false;
    function finish() {
      if (done) return;
      done = true;
      markRead(series, post);
    }

    var end = document.querySelector('.sg-box[data-sg-end="true"][data-sg-current]');
    if (end && "IntersectionObserver" in window) {
      var io = new IntersectionObserver(function (entries) {
        entries.forEach(function (e) {
          if (e.isIntersecting) {
            finish();
            io.disconnect();
          }
        });
      });
      io.observe(end);
      return;
    }

    // 沒有底部導覽時，以捲動到頁面 85% 視為讀完
    function onScroll() {
      var doc = document.documentElement;
      var scrolled = (window.scrollY + window.innerHeight) / Math.max(doc.scrollHeight, 1);
      if (scrolled >= 0.85) {
        finish();
        window.removeEventListener("scroll", onScroll);
      }
    }
    window.addEventListener("scroll", onScroll, { passive: true });
    onScroll();
  }

  function init() {
    if (!boxes().length) return;
    render();
    trackCurrentPost();
    window.addEventListener("storage", function (e) {
      if (e.key === KEY) render();
    });
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
