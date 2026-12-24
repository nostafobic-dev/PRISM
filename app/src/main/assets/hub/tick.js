// 2.1.1 (N-406): the beat for screen.js in browsers that don't hand a page the screen's frames themselves. A worker's
// timer keeps its pace while the tab is hidden, as it is once you share another window; the page's own would not.
setInterval(() => postMessage(0), 33);
