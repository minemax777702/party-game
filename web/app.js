(function () {
    "use strict";
    var app = document.getElementById("app"), status = document.getElementById("status");
    var tv = location.pathname === "/tv" || location.pathname === "/";
    if (tv) document.body.className = "tv";
    var session = null, state = null, pending = false, rendering = "", socket, refreshing = false, refreshAgain = false, generation = 0;
    function store(value) {
        session = value; generation++;
        try { if (value) sessionStorage.setItem("party-session", JSON.stringify(value)); else sessionStorage.removeItem("party-session"); } catch (ignored) {}
    }
    if (!tv) {
        try { session = JSON.parse(sessionStorage.getItem("party-session") || "null"); } catch (ignored) {}
        var fragment = location.hash.slice(1).split(":");
        if (fragment.length === 2) { store({id:fragment[0],token:fragment[1]}); history.replaceState(null,"",location.pathname); }
    }
    function request(method, url, data, callback) {
        var xhr = new XMLHttpRequest();
        xhr.open(method, url, true);
        xhr.timeout = 4000;
        if (data) xhr.setRequestHeader("Content-Type","application/json; charset=utf-8");
        xhr.onload = function () {
            try { var result = JSON.parse(xhr.responseText); callback(xhr.status >= 200 && xhr.status < 300 ? null : (result.error || "Ошибка сервера"), result); }
            catch (error) { callback("Некорректный ответ сервера"); }
        };
        xhr.onerror = xhr.ontimeout = function () { callback("Связь с хостом потеряна"); };
        xhr.send(data ? JSON.stringify(data) : null);
    }
    function command(action, fields, done) {
        if (pending) return;
        pending = true;
        var data = fields || {};
        data.action = action;
        if (session) { data.id = session.id; data.token = session.token; }
        request("POST","/api/command",data,function (error,result) {
            pending = false;
            status.textContent = error || "";
            if (!error && done) done(result);
            if (!error) refresh();
        });
    }
    function element(tag,text,cls) {
        var node = document.createElement(tag);
        if (text !== null && text !== undefined) node.textContent = text;
        if (cls) node.className = cls;
        return node;
    }
    function button(parent,text,action,disabled) {
        var node = element("button",text);
        node.disabled = !!disabled;
        node.onclick = action;
        parent.appendChild(node);
    }
    function refresh() {
        if (refreshing) { refreshAgain = true; return; }
        refreshing = true;
        var requestedGeneration = generation;
        request("GET","/api/state",null,function (error,result) {
            refreshing = false;
            if (refreshAgain || requestedGeneration !== generation) { refreshAgain = false; refresh(); if (requestedGeneration !== generation) return; }
            if (error) { status.textContent = error; return; }
            if (status.textContent === "Связь с хостом потеряна") status.textContent = "";
            state = result;
            if (session && !state.players.some(function(p){return p.id === session.id;})) store(null);
            render();
        });
    }
    function render() {
        if (!state) return;
        var me = session && state.players.filter(function(p){return p.id === session.id;})[0];
        var key = JSON.stringify([state.phase,state.round,state.players,state.correct,state.options,state.code,!!me]);
        if (key === rendering) {
            var timer = document.getElementById("timer");
            if (timer) timer.textContent = Math.ceil(state.remaining/1000) + " с";
            return;
        }
        if (!tv && !me && document.getElementById("join-form")) return;
        rendering = key;
        app.textContent = "";
        app.appendChild(element("h1","Party Game"));
        if (!tv && !me) {
            var form = element("section"); form.id = "join-form";
            form.appendChild(element("h2","Войти в игру"));
            var name = element("input"); name.placeholder = "Ваше имя"; name.maxLength = 24; name.setAttribute("aria-label","Имя");
            var code = element("input"); code.placeholder = "Код комнаты"; code.maxLength = 4; code.inputMode = "numeric"; code.setAttribute("aria-label","Код комнаты");
            form.appendChild(name); form.appendChild(code);
            button(form,"Подключиться",function(){command("join",{name:name.value,code:code.value},function(result){store(result);rendering="";});});
            app.appendChild(form); return;
        }
        if (state.phase === "LOBBY") {
            var lobby = element("section");
            lobby.appendChild(element("h2",tv ? "Присоединяйтесь к игре" : "Лобби"));
            if (tv) {
                var join = element("div",null,"join"), image = element("img"); image.src="/qr"; image.alt="QR-код подключения";
                join.appendChild(image);
                var details=element("div"); details.appendChild(element("p","Откройте на смартфоне")); details.appendChild(element("p",state.joinUrl)); details.appendChild(element("div",state.code,"code")); join.appendChild(details); lobby.appendChild(join);
            }
            lobby.appendChild(element("p","Игроков: "+state.players.length+"/8"));
            app.appendChild(lobby);
            if (me && me.host) button(app,"Начать викторину",function(){command("start");},state.players.filter(function(p){return p.connected;}).length<2);
            else if (me) button(app,"Выйти",function(){command("leave",{},function(){store(null);rendering="";});});
        } else if (state.phase === "QUESTION" || state.phase === "REVEAL") {
            var section=element("section"); section.appendChild(element("p","Вопрос "+state.round+" / "+state.total,"muted"));
            section.appendChild(element("h2",state.question));
            if (state.phase === "QUESTION") {var timer=element("div",Math.ceil(state.remaining/1000)+" с","timer");timer.id="timer";section.appendChild(timer);}
            var options=element("div",null,"options");
            state.options.forEach(function(option,index){
                if (tv || state.phase === "REVEAL") options.appendChild(element("div",option,"option"+(state.correct===index?" correct":"")));
                else button(options,option,function(){command("answer",{round:state.round,option:index});},me.answered);
            });
            section.appendChild(options);
            if (!tv && me.answered && state.phase === "QUESTION") section.appendChild(element("p","Ответ принят. Ожидайте остальных."));
            app.appendChild(section);
            if (me && me.host && state.phase === "REVEAL") button(app,state.round===state.total?"Результаты":"Следующий вопрос",function(){command("next");});
        } else if (state.phase === "RESULTS") {
            app.appendChild(element("h2","Результаты"));
            if (me && me.host) button(app,"Новая игра",function(){command("reset");});
        }
        var players=element("section"), ordered=state.players.slice();
        if (state.phase === "RESULTS") ordered.sort(function(a,b){return b.score-a.score;});
        ordered.forEach(function(p){
            var row=element("div",null,"player");row.appendChild(element("span",p.name+(p.host?" · Хост":"")+(p.connected?"":" · Нет связи")));
            row.appendChild(element("span",state.phase==="QUESTION"?(p.answered?"✓":"…"):(p.score+" очков")));players.appendChild(row);
        });
        app.appendChild(players);
        if(me && me.host && state.phase!=="LOBBY" && state.phase!=="RESULTS") button(app,"Завершить игру",function(){if(confirm("Завершить текущую игру?"))command("reset");});
    }
    function connect() {
        if (!window.WebSocket) return;
        try {
            socket = new WebSocket("ws://"+location.hostname+":8081");
            socket.onmessage=function(){refresh();};
            socket.onclose=function(){setTimeout(connect,2500);};
            socket.onerror=function(){socket.close();};
        } catch (ignored) {}
    }
    if(session) command("reconnect");
    setInterval(function(){if(session) command("reconnect");},5000);
    refresh(); connect(); setInterval(refresh,1000);
}());
