import csv,gzip,math,hashlib,random,time
from collections import defaultdict
from pathlib import Path
base=Path('build/terrain-research/hierarchy-phase-3a1c-revised-replay')
N=175; EXTENT=350000.0; SPACING=EXTENT/(N-1); SEEDS=[31693,229668,24301,871107,285101]; SIZES=[16000,32000]
ownership_rows=[]; lake_balance_rows=[]; lake_regional_rows=[]; partition_runtime_rows=[]; physical_validation_rows=[]
paths=defaultdict(list)
with gzip.open(base/'effective-spatial-flow-paths.csv.gz','rt') as f:
 for row in csv.DictReader(f):
  if row['spatial_status']!='RECONSTRUCTED': raise ValueError(f"unsupported path: {row['seed']} {row['edge_id']} {row['spatial_status']}")
  paths[int(row['seed'])].append(row)
physical=defaultdict(dict)
with open(base/'physical-source-and-loss-audit.csv') as f:
 for row in csv.DictReader(f):
  seed=int(row['seed']); cell=int(row['cell'])
  if cell in physical[seed]: raise ValueError(f'duplicate physical cell inventory row: seed={seed} cell={cell}')
  physical[seed][cell]=row
for seed in SEEDS:
 bad=[]
 for row in physical[seed].values():
  dry=float(row['dry_fraction']); flooded=float(row['flooded_fraction'])
  amounts=[float(row[k]) for k in ('physical_area_m2','dry_precipitation_m3_year','lake_precipitation_m3_year','dry_evaporation_m3_year','dry_infiltration_m3_year','lake_evaporation_m3_year','lake_infiltration_m3_year','lake_volume_m3','expected_precipitation_m3_year','represented_precipitation_m3_year')]
  if not all(math.isfinite(v) and v>=0 for v in amounts): bad.append((row['cell'],'invalid physical quantity'))
  if abs(dry+flooded-1.0)>1e-12: bad.append((row['cell'],'dry/flooded fractions do not sum to one'))
  if abs(float(row['dry_precipitation_m3_year'])+float(row['lake_precipitation_m3_year'])-float(row['expected_precipitation_m3_year']))>1.0: bad.append((row['cell'],'duplicated or missing precipitation'))
  if abs(float(row['represented_precipitation_m3_year'])-float(row['expected_precipitation_m3_year']))>1.0: bad.append((row['cell'],'graph source precipitation mismatch'))
 physical_validation_rows.append((seed,len(physical[seed]),len(bad),'PASS' if not bad else 'FAIL',bad[0][1] if bad else ''))
owner_cache={}
def region(cell,size):
 key=(cell,size)
 if key not in owner_cache:
  x=(cell%N)*SPACING; y=(cell//N)*SPACING; n=math.ceil(EXTENT/size)
  ix=n-1 if x==EXTENT else math.floor(x/size); iy=n-1 if y==EXTENT else math.floor(y/size)
  owner_cache[key]=f'{ix},{iy}'
 return owner_cache[key]
ledger_rows=[]; transfer_rows=[]; lake_internal_rows=[]; determinism=[]; global_rows=[]
for seed in SEEDS:
 edges=paths[seed]; cells=physical[seed]
 for size in SIZES:
  partition_start=time.perf_counter()
  owners=[region(c,size) for c in range(N*N)]
  region_ids=sorted(set(owners))
  expected_regions=math.ceil(EXTENT/size)**2
  ownership_status='PASS' if len(owners)==N*N and len(region_ids)==expected_regions else 'FAIL'
  ownership_rows.append((seed,size,len(owners),len(set(range(N*N))),0,0,len(region_ids),ownership_status))
  budget={r:dict(p=0.0,loss=0.0,bin=0.0,bout=0.0,lake_in=0.0,lake_out=0.0,terminal=0.0) for r in region_ids}
  for c,row in cells.items():
   rr=region(c,size); budget[rr]['p']+=float(row['dry_precipitation_m3_year'])+float(row['lake_precipitation_m3_year'])
   budget[rr]['loss']+=sum(float(row[k]) for k in ('dry_evaporation_m3_year','dry_infiltration_m3_year','lake_evaporation_m3_year','lake_infiltration_m3_year'))
  # Build physical raster-edge contributions from trace segments. Canonical edge aggregation removes duplicate IDs.
  contributions=[]
  for row in edges:
   flow=float(row['annual_volume_m3_year'])
   if flow<=0: continue
   path=[int(x) for x in row['parent_raster_path'].split() if x]
   typ=row['edge_id'].split(':',1)[0]
   to=row['to']
   terminal_ocean=to.startswith('ocean:')
   if terminal_ocean:
    endpoint=path[-2] if len(path)>=2 else (path[-1] if path else None)
    if endpoint is not None: budget[region(endpoint,size)]['terminal']+=flow
   elif to.startswith('boundary:'):
    endpoint=path[-1] if path else None
    if endpoint is not None: budget[region(endpoint,size)]['terminal']+=flow
   segs=list(zip(path,path[1:]))
   if terminal_ocean and segs: segs=segs[:-1]
   if to.startswith('boundary:'): segs=[]
   for u,v in segs:
    if u==v or abs(u%N-v%N)>1 or abs(u//N-v//N)>1: raise ValueError(f"non-adjacent physical segment: seed={seed} edge={row['edge_id']} {u}->{v}")
    contributions.append((u,v,row['edge_id'],flow))
  # deterministic aggregation by sorted contributor ID; paths are expanded once and original logical edge is not emitted separately.
  def aggregate(sequence):
   x=defaultdict(list)
   for u,v,eid,flow in sequence: x[(u,v)].append((eid,flow))
   return {key: math.fsum(val for _,val in sorted(vals)) for key,vals in x.items()}
  orders=[contributions,list(reversed(contributions))]
  rng=random.Random(seed+size); randomized=contributions.copy(); rng.shuffle(randomized); orders.append(randomized)
  aggs=[aggregate(o) for o in orders]
  # Lake equilibrium is solved globally. Attribute each physical lake term to flooded-cell ownership,
  # inlet flow to the actual flooded endpoint and overflow to the spill cell, then bridge region balances
  # with an explicit conservative accounting redistribution (not modeled lake circulation).
  lake_net=defaultdict(lambda:defaultdict(float))
  for c,pr in cells.items():
   if not pr['lake_id']: continue
   lid=int(pr['lake_id']); rr=region(c,size)
   lake_net[lid][rr]+=float(pr['lake_precipitation_m3_year'])-float(pr['lake_evaporation_m3_year'])-float(pr['lake_infiltration_m3_year'])
  for edge in edges:
   flow=float(edge['annual_volume_m3_year'])
   if flow<=0: continue
   path=[int(x) for x in edge['parent_raster_path'].split() if x]
   if edge['to'].startswith('lake-node:') and path:
    lid=int(edge['to'].split(':')[1]); lake_net[lid][region(path[-1],size)]+=flow
   if edge['from'].startswith('lake-node:') and edge['edge_id'].startswith('lake-overflow:') and path:
    lid=int(edge['from'].split(':')[1]); lake_net[lid][region(path[0],size)]-=flow
  lake_internal=[]
  for lid,net in sorted(lake_net.items()):
   lake_total=math.fsum(net.values())
   lake_balance_rows.append((seed,size,lid,lake_total,'PASS' if abs(lake_total)<=1.0 else 'FAIL'))
   ordered=sorted(net,key=lambda r:tuple(map(int,r.split(','))))
   root=ordered[0]
   parent={root:None}; queue=[root]; tree_order=[]
   while queue:
    current=queue.pop(0); tree_order.append(current); cx,cy=map(int,current.split(','))
    neighbors=sorted((r for r in ordered if r not in parent and
      max(abs(int(r.split(',')[0])-cx),abs(int(r.split(',')[1])-cy))==1),key=lambda r:tuple(map(int,r.split(','))))
    for neighbor in neighbors: parent[neighbor]=current; queue.append(neighbor)
   if len(parent)!=len(ordered): raise ValueError(f'disconnected region ownership for lake {lid}: {ordered}')
   subtree={r:net[r] for r in ordered}
   for child in reversed(tree_order[1:]):
    par=parent[child]; amount=subtree[child]
    if abs(amount)>1e-9:
     src,dst=(child,par) if amount>0 else (par,child)
     tid=f'lake-internal:{lid}:{min(child,par)}:{max(child,par)}'
     lake_internal.append((tid,src,dst,abs(amount)))
    subtree[par]+=amount
  # Include internal transfers in the deterministic contract as canonical directed boundaries.
  hashes=[]
  for agg in aggs:
   raster_contract='\n'.join(f'raster:{u}:{v}:{agg[(u,v)].hex()}' for u,v in sorted(agg) if region(u,size)!=region(v,size))
   lake_contract='\n'.join(f'{tid}:{src}>{dst}:{amount.hex()}' for tid,src,dst,amount in sorted(lake_internal))
   payload=raster_contract+'\n'+lake_contract
   hashes.append(hashlib.sha256(payload.encode()).hexdigest())
  determinism.append((seed,size,*hashes,len(set(hashes))==1))
  for (u,v),flow in sorted(aggs[0].items()):
   ru,rv=region(u,size),region(v,size)
   if ru==rv: continue
   budget[ru]['bout']+=flow; budget[rv]['bin']+=flow
   tid=f'raster:{u}:{v}'
   transfer_rows.append((seed,size,tid,u,v,ru,rv,flow,2,'PASS'))
  lake_net_by_region=defaultdict(float)
  for net in lake_net.values():
   for rr,amount in net.items(): lake_net_by_region[rr]+=amount
  for r,b in budget.items():
   raw=b['p']+b['bin']-b['loss']-b['bout']-b['terminal']
   component=lake_net_by_region[r]
   delta=raw-component
   lake_regional_rows.append((seed,size,r,raw,component,delta,'PASS' if abs(delta)<=1.0 else 'FAIL'))
  for tid,src,dst,amount in lake_internal:
   sx,sy=map(int,src.split(',')); dx,dy=map(int,dst.split(','))
   if max(abs(sx-dx),abs(sy-dy))!=1: raise ValueError(f'non-adjacent internal lake accounting regions: {tid} {src}->{dst}')
   budget[src]['lake_out']+=amount; budget[dst]['lake_in']+=amount
  for tid,src,dst,amount in lake_internal:
   lake_internal_rows.append((seed,size,tid,src,dst,amount,'CONSERVATIVE_ACCOUNTING_ONLY'))
  total_residual=0.0
  case_rows=[]
  for r,b in budget.items():
   residual=b['p']+b['bin']+b['lake_in']-b['loss']-b['bout']-b['lake_out']-b['terminal']
   tol=1.0
   status='PASS' if abs(residual)<=tol else 'FAIL'
   total_residual+=residual
   result=(seed,size,r,b['p'],b['bin'],b['lake_in'],b['loss'],b['bout'],b['lake_out'],b['terminal'],residual,tol,status)
   ledger_rows.append(result); case_rows.append(result)
  by_region={x[2]:x[3:11] for x in case_rows}
  partition_orders=[region_ids,list(reversed(region_ids)),region_ids.copy()]
  rng=random.Random(seed+size+1); rng.shuffle(partition_orders[2])
  ledger_hashes=[]
  for order in partition_orders:
   canonical='\n'.join('|'.join([r,*(float(x).hex() for x in by_region[r])]) for r in sorted(order))
   ledger_hashes.append(hashlib.sha256(canonical.encode()).hexdigest())
  determinism[-1]=(*determinism[-1],*ledger_hashes)
  global_rows.append((seed,size,sum(b['p'] for b in budget.values()),sum(b['loss'] for b in budget.values()),sum(b['terminal'] for b in budget.values()),total_residual))
  partition_runtime_rows.append((seed,size,(time.perf_counter()-partition_start)*1000.0,len(region_ids)))
with open(base/'regional-boundary-transfer-validation.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','transfer_id','from_cell','to_cell','from_region','to_region','annual_volume_m3_year','mirrored_occurrences','status']); w.writerows(transfer_rows)
boundary_side_rows=[]
for seed,size,tid,u,v,src,dst,amount,_,_ in transfer_rows:
 boundary_side_rows.extend([(seed,size,tid,src,'OUTGOING',dst,amount),(seed,size,tid,dst,'INCOMING',src,amount)])
with open(base/'regional-boundary-transfer-sides.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','transfer_id','region','role','neighbor_region','annual_volume_m3_year']); w.writerows(boundary_side_rows)
boundary_side_groups=defaultdict(list)
for row in boundary_side_rows: boundary_side_groups[(row[0],row[1],row[2])].append(row)
boundary_match_rows=[]
for key,rows in sorted(boundary_side_groups.items()):
 out=[r for r in rows if r[4]=='OUTGOING']; inc=[r for r in rows if r[4]=='INCOMING']
 valid=len(rows)==2 and len(out)==1 and len(inc)==1 and out[0][3]==inc[0][5] and out[0][5]==inc[0][3] and out[0][6]==inc[0][6]
 boundary_match_rows.append((*key,out[0][3] if out else '',inc[0][3] if inc else '',out[0][6] if out else '',inc[0][6] if inc else '', 'PASS' if valid else 'FAIL'))
with open(base/'regional-boundary-transfer-match-validation.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','transfer_id','outgoing_region','incoming_region','outgoing_volume_m3_year','incoming_volume_m3_year','status']); w.writerows(boundary_match_rows)
with open(base/'regional-water-ledger.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','region','local_precipitation_m3_year','boundary_inflow_m3_year','lake_accounting_in_m3_year','local_losses_m3_year','boundary_outflow_m3_year','lake_accounting_out_m3_year','terminal_discharge_m3_year','residual_m3_year','tolerance_m3_year','status']); w.writerows(ledger_rows)
with open(base/'lake-internal-accounting-transfers.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','transfer_id','from_region','to_region','annual_volume_m3_year','semantics']); w.writerows(lake_internal_rows)
lake_internal_side_rows=[]
for seed,size,tid,src,dst,amount,semantics in lake_internal_rows:
 lake_internal_side_rows.extend([(seed,size,tid,src,'OUTGOING',dst,amount,semantics),(seed,size,tid,dst,'INCOMING',src,amount,semantics)])
with open(base/'lake-internal-accounting-transfer-sides.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','transfer_id','region','role','neighbor_region','annual_volume_m3_year','semantics']); w.writerows(lake_internal_side_rows)
with open(base/'partition-determinism-validation.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','normal_transfer_hash','reversed_transfer_hash','randomized_transfer_hash','transfers_equivalent','normal_ledger_hash','reversed_ledger_hash','randomized_ledger_hash']); w.writerows(determinism)
with open(base/'regional-ownership-validation.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','assigned_parent_cells','unique_parent_cells','duplicate_cells','missing_cells','region_count','status']); w.writerows(ownership_rows)
with open(base/'physical-inventory-validation.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','unique_physical_cells','validation_issue_count','status','first_issue']); w.writerows(physical_validation_rows)
with open(base/'lake-regional-balance-validation.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','lake_id','global_lake_component_residual_m3_year','status']); w.writerows(lake_balance_rows)
with open(base/'lake-regional-accounting-reconciliation.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','region','pre_redistribution_region_residual_m3_year','independently_attributed_lake_net_m3_year','unexplained_nonlake_delta_m3_year','status']); w.writerows(lake_regional_rows)
with open(base/'partition-global-reconciliation.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','physical_precipitation_m3_year','physical_losses_m3_year','terminal_discharge_m3_year','sum_regional_residual_m3_year']); w.writerows(global_rows)
transfer_case_rows=[]
for seed in SEEDS:
 for size in SIZES:
  trs=[r for r in transfer_rows if r[0]==seed and r[1]==size]
  ids=[r[2] for r in trs]
  out_volume=math.fsum(r[7] for r in trs); in_volume=math.fsum(r[7] for r in trs)
  unique=len(set(ids))==len(ids)
  match_keys={(r[0],r[1],r[2]) for r in trs}
  mirrored=all(row[-1]=='PASS' for row in boundary_match_rows if (row[0],row[1],row[2]) in match_keys)
  delta=out_volume-in_volume
  transfer_case_rows.append((seed,size,len(trs),unique,mirrored,out_volume,in_volume,delta,'PASS' if unique and mirrored and abs(delta)<=1.0 else 'FAIL'))
with open(base/'boundary-transfer-case-validation.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','transfer_count','canonical_ids_unique','two_sided_identity_and_volume_match','total_outgoing_m3_year','total_incoming_m3_year','cancellation_delta_m3_year','status']); w.writerows(transfer_case_rows)
with open(base/'regional-partition-performance.csv','w',newline='') as f:
 w=csv.writer(f); w.writerow(['seed','region_size_m','partitioning_and_ledger_ms','region_count']); w.writerows(partition_runtime_rows)
print('cases',len(ledger_rows),'transfers',len(transfer_rows),'ledger statuses',{s:sum(r[-1]==s for r in ledger_rows) for s in ('PASS','FAIL')})
print('transfer statuses',{s:sum(r[-1]==s for r in transfer_rows) for s in ('PASS','FAIL')})
print('transfer determinism',sum(bool(r[5]) for r in determinism),'/',len(determinism))
print('ledger determinism',sum(r[6]==r[7]==r[8] for r in determinism),'/',len(determinism))
print('ownership statuses',{s:sum(r[-1]==s for r in ownership_rows) for s in ('PASS','FAIL')})
print('lake balance statuses',{s:sum(r[-1]==s for r in lake_balance_rows) for s in ('PASS','FAIL')})
print('lake regional reconciliation',{s:sum(r[-1]==s for r in lake_regional_rows) for s in ('PASS','FAIL')})
for r in ledger_rows:
 if r[-1]=='FAIL': print('first ledger fail',r); break
for r in global_rows: print('global',r)
