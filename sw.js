self.addEventListener('install',()=>self.skipWaiting());
self.addEventListener('push',e=>{let d={};try{d=e.data.json()}catch(x){}
 e.waitUntil(self.registration.showNotification(d.title||'مرحال',{body:d.body||'',data:d.url||'./',dir:'rtl',lang:'ar',vibrate:[300,150,300,150,300],requireInteraction:true,tag:d.tag||d.url,renotify:true}))});
self.addEventListener('notificationclick',e=>{e.notification.close();const url=e.notification.data;
 e.waitUntil(clients.matchAll({type:'window',includeUncontrolled:true}).then(list=>{const w=list.find(c=>c.url.split(/[?#]/)[0]===url);return w?w.focus():clients.openWindow(url)}))});
