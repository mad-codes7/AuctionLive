import React, {useEffect,useState} from 'react';
import {createRoot} from 'react-dom/client';
import './styles.css';
function App(){
 const [status,setStatus]=useState('Checking');
 const [dark,setDark]=useState(false);
 useEffect(()=>{const controller=new AbortController();fetch('/actuator/health',{signal:controller.signal}).then(async r=>{if(!r.ok)throw Error();const data=await r.json();setStatus(data.status==='UP'?'Online':'Unavailable');}).catch(()=>{if(!controller.signal.aborted)setStatus('Unavailable');});return()=>controller.abort();},[]);
 return <main data-theme={dark?'obsidian':'minimal'}><header><strong>AuctionLive.</strong><button onClick={()=>setDark(v=>!v)}>Switch theme</button></header><section><p>REAL-TIME AUCTIONS / DEVELOPMENT</p><h1>Every bid counts.</h1><p>Application foundation. Auction workflows are not implemented yet.</p><article role="status">Backend: {status}</article></section></main>;
}
createRoot(document.getElementById('root')!).render(<React.StrictMode><App/></React.StrictMode>);
