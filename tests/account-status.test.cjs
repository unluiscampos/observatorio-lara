const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm');
const source=fs.readFileSync(require('node:path').join(__dirname,'../assets/index.html'),'utf8');
const code=source.slice(source.indexOf('let accountRows='),source.indexOf('function checkSession()'));
function harness(){
 const elements=new Map(),calls=[];
 const element=()=>{const hidden=new Set();return {children:[],disabled:false,_text:'',set textContent(t){this._text=t;this.children=[]},get textContent(){return this._text},classList:{add:x=>hidden.add(x),remove:x=>hidden.delete(x),contains:x=>hidden.has(x)},appendChild(x){this.children.push(x)},append(...x){this.children.push(...x)},scrollIntoView(){}}};
 const $=id=>{if(!elements.has(id))elements.set(id,element());return elements.get(id)};
 const context={$,document:{createElement:element},window:{},Lara:{accountManage:(...args)=>calls.push(args)},accountUser:{username:'admin',role:'admin'}};
 vm.createContext(context);vm.runInContext(code,context);
 const run=s=>vm.runInContext(s,context);
 const reply=r=>context.window.accountManageResult(JSON.stringify(r));
 $('statusConfirm').classList.add('hidden');
 reply({action:'list',users:[{username:'admin',role:'admin',active:true},{username:'prueba',role:'user',active:true}]});
 return {run,reply,calls,$,context};
}
test('Inactivar abre confirmación HTML; confirmar envía solicitud y refleja respuesta real',()=>{
 const h=harness();
 h.$('userList').children[1].children[1].onclick();
 assert.equal(h.$('statusConfirm').classList.contains('hidden'),false);
 assert.equal(h.calls.length,0);
 h.run('submitAccountStatus();submitAccountStatus()');
 assert.deepEqual(h.calls,[['status','prueba','false']]);
 assert.equal(h.$('userList').children[1].children[1].disabled,true);
 h.reply({action:'status',user:{username:'prueba',role:'user',active:false}});
 assert.match(h.$('accountMessage').textContent,/inactivado/);
 assert.equal(h.$('userList').children[1].children[1].textContent,'Activar');
 assert.deepEqual(h.calls[1],['list','','']);
 h.reply({action:'list',users:[{username:'prueba',role:'user',active:false}]});
 h.$('userList').children[0].children[1].onclick();
 h.run('submitAccountStatus()');
 assert.deepEqual(h.calls[2],['status','prueba','true']);
});
test('Cancelar, administrador protegido y usuario normal sin permiso',()=>{
 const h=harness();
 h.run("changeAccountStatus('prueba',false);cancelAccountStatus();submitAccountStatus();changeAccountStatus('admin',false);submitAccountStatus()");
 assert.equal(h.calls.length,0);
 h.context.accountUser={role:'user',username:'prueba'};
 h.run("changeAccountStatus('prueba',false);submitAccountStatus();loadAccounts()");
 assert.equal(h.calls.length,0);
});
test('Error de servidor no muestra estado falso y permite reintentar',()=>{
 const h=harness();
 h.run("changeAccountStatus('prueba',false);submitAccountStatus()");
 h.reply({error:'No se pudo cambiar el estado'});
 assert.equal(h.$('userList').children[1].children[1].textContent,'Inactivar');
 assert.equal(h.$('userList').children[1].children[1].disabled,false);
 assert.match(h.$('accountMessage').textContent,/No se pudo/);
});
