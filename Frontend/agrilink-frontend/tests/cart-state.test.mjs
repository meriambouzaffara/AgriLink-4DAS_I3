import test from 'node:test';
import assert from 'node:assert/strict';
import { addCartProduct, formatMillis, readCart, setCartQuantity, subtotalMillis, toMillis, toOrderRequest, totalMillis } from '../src/app/services/cart-state.ts';
const tomato={id:101,name:'Tomates',unitPrice:5,availableQuantity:100};
const potato={id:102,name:'Pommes de terre',unitPrice:3,availableQuantity:150};
test('adds one product and computes subtotal',()=>{const items=addCartProduct([],tomato,10);assert.equal(items.length,1);assert.equal(subtotalMillis(items[0]),50000);});
test('aggregates duplicate development products',()=>{const items=addCartProduct(addCartProduct([],tomato,4),tomato,6);assert.equal(items.length,1);assert.equal(items[0].quantity,10);});
test('computes multiple line total without floating artifacts',()=>{const items=addCartProduct(addCartProduct([],tomato,10),potato,5);assert.equal(formatMillis(totalMillis(items)),'65.000');});
test('rounds line subtotal HALF_UP to three decimals',()=>{const item=addCartProduct([],{id:9,name:'Test',unitPrice:1.005,availableQuantity:10},1.5)[0];assert.equal(formatMillis(subtotalMillis(item)),'1.508');});
test('rejects zero, negative and invalid quantities',()=>{for(const q of [0,-1,NaN,Infinity,0.0001])assert.throws(()=>addCartProduct([],tomato,q));});
test('rejects quantity beyond available stock',()=>assert.throws(()=>addCartProduct([],tomato,101),/Stock/));
test('sets quantity and rejects excess',()=>{const items=addCartProduct([],tomato,2);assert.equal(setCartQuantity(items,101,3)[0].quantity,3);assert.throws(()=>setCartQuantity(items,101,101),/Stock/);});
test('supports removing an item by product ID',()=>{const items=addCartProduct(addCartProduct([],tomato,1),potato,1);assert.deepEqual(items.filter(i=>i.productId!==101).map(i=>i.productId),[102]);});
test('restores valid persisted data',()=>{const items=addCartProduct([],tomato,2);assert.deepEqual(readCart(JSON.stringify(items)),items);});
test('rejects malformed and duplicate persisted data',()=>{const item=addCartProduct([],tomato,1)[0];assert.deepEqual(readCart('{bad'),[]);assert.deepEqual(readCart(JSON.stringify([item,item])),[]);assert.deepEqual(readCart(JSON.stringify([{...item,quantity:-2}])),[]);});
test('sends trimmed delivery address and only product IDs and quantities', () => {
  const items = addCartProduct(addCartProduct([], tomato, 2), potato, 1);
  assert.deepEqual(toOrderRequest(items, '  Midoun, Djerba, Tunisia  '), {
    deliveryAddress: 'Midoun, Djerba, Tunisia',
    lignes: [{ produitId: 101, quantite: 2 }, { produitId: 102, quantite: 1 }],
  });
});
test('validates address length after trimming', () => {
  const items = addCartProduct([], tomato, 1);
  assert.throws(() => toOrderRequest(items, '   '), /adresse/);
  assert.throws(() => toOrderRequest(items, 'a'.repeat(256)), /255/);
  for (const n of [1, 255]) {
    const value = 'a'.repeat(n);
    assert.equal(toOrderRequest(items, ' ' + value + ' ').deliveryAddress, value);
  }
});
test('rejects checkout when stock has fallen',()=>{const items=addCartProduct([],tomato,10);items[0].availableQuantity=5;assert.throws(()=>toOrderRequest(items,'Tunis'),/stock/);});
test('rejects empty checkout',()=>assert.throws(()=>toOrderRequest([],'Tunis'),/vide/));
test('enforces three decimal places',()=>{assert.equal(toMillis(1.234),1234);assert.throws(()=>toMillis(1.2345));});
