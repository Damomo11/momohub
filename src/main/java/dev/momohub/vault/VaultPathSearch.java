package dev.momohub.vault;

import java.util.Arrays;
import java.util.concurrent.CancellationException;

/** Exact open travelling-salesman search with a Held-Karp spanning-tree lower bound. */
final class VaultPathSearch {
    private static final byte REQUIRED=1, FORBIDDEN=-1;
    private static final double EPS=1e-8;
    private final int n;
    private final double[][] distance;
    private final byte[][] rule;
    private final int[] required, parent, degree;
    private final double[] cheapest;
    private int[] best;
    private double upper=Double.POSITIVE_INFINITY;

    VaultPathSearch(double[][] distance) {
        this.distance=distance;
        n=distance.length-2;
        rule=new byte[n+2][n+2];
        required=new int[n+2];
        degree=new int[n+2];
        parent=new int[n+2];
        cheapest=new double[n];
    }

    private static void checkCancelled() {
        if(Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    // Get a complete upper bound quickly, then improve it with alternative starting edges.
    int[] initialPath() {
        int[] path=new int[n+2];
        path[0]=n;
        path[n+1]=n+1;
        for(int first=-1;first<n;first++) {
            checkCancelled();
            for(int i=1;i<=n;i++) path[i]=i-1;
            if(first>=0) swap(path,1,first+1);
            for(int i=first<0?1:2;i<=n;i++) {
                double[] edges=distance[path[i-1]];
                int nearest=i;
                for(int j=i+1;j<=n;j++) if(edges[path[j]]<edges[path[nearest]]) nearest=j;
                swap(path,i,nearest);
            }
            boolean improved;
            do {
                checkCancelled();
                improved=false;
                for(int i=1;i<n;i++) for(int j=i+1;j<=n;j++) {
                    int a=path[i-1],b=path[i],c=path[j],d=path[j+1];
                    if(distance[a][c]+distance[b][d]+EPS<distance[a][b]+distance[c][d]) {
                        for(int l=i,r=j;l<r;l++,r--) swap(path,l,r);
                        improved=true;
                    }
                }
            } while(improved);
            double cost=0;
            for(int i=1;i<=n;i++) cost+=distance[path[i-1]][path[i]];
            if(cost<upper) {
                best=Arrays.copyOfRange(path,1,n+1);
                upper=cost;
            }
        }
        return best;
    }

    private static void swap(int[] path,int i,int j) {
        int t=path[i];
        path[i]=path[j];
        path[j]=t;
    }

    int[] solve() {
        branch(new double[n+2],true);
        return best;
    }

    private void branch(double[] seed,boolean root) {
        double[] price=seed.clone(), strongest=seed;
        double bound=Double.NEGATIVE_INFINITY, scale=root?1.6:.8;
        int stale=0, a=-1,b=-1;
        // Iteration limits only control bound tightening. Both subproblems are still searched.
        for(int step=0;step<(root?240:36);step++) {
            checkCancelled();
            double lower=tree(price);
            if(lower>=upper-EPS) return;
            int norm=0;
            for(int i=0;i<n;i++) norm+=(degree[i]-2)*(degree[i]-2);
            if(norm==0) {
                // A connected tree with the two prescribed leaves and all other degrees two.
                upper=lower;
                best=readPath();
                return;
            }
            if(lower>bound+EPS) {
                bound=lower;
                strongest=price.clone();
                stale=0;
                int score=-1;
                for(int i=1;i<n+2;i++) {
                    int j=parent[i];
                    if(rule[i][j]!=0 || Math.max(degree[i],degree[j])<=2) continue;
                    if(degree[i]+degree[j]>score) {
                        a=i;
                        b=j;
                        score=degree[i]+degree[j];
                    }
                }
            } else if(++stale>=(root?12:4)) {
                scale*=.5;
                stale=0;
            }
            double change=scale*(upper-lower)/norm;
            for(int i=0;i<n;i++) price[i]+=change*(degree[i]-2);
        }
        // Every tour either omits this edge or uses it. A required edge consumes a slot
        // at each end, so saturated vertices can no longer acquire extra neighbours.
        rule[a][b]=rule[b][a]=FORBIDDEN;
        branch(strongest,false);
        if(bound<upper-EPS) {
            rule[a][b]=rule[b][a]=REQUIRED;
            required[a]++;
            required[b]++;
            branch(strongest,false);
            required[a]--;
            required[b]--;
        }
        rule[a][b]=rule[b][a]=0;
    }

    private double weight(int i,int j,double[] price) {
        if(rule[i][j]==REQUIRED) return Double.NEGATIVE_INFINITY;
        if(rule[i][j]==FORBIDDEN || required[i]==(i<n?2:1) || required[j]==2)
            return Double.POSITIVE_INFINITY;
        return distance[i][j]+price[i]+price[j];
    }

    // Prim on the vaults plus one edge for each leaf. Pricing each vault by degree-2
    // leaves every feasible tour unchanged, so this minimum is a valid lower bound.
    private double tree(double[] price) {
        Arrays.fill(degree,0);
        Arrays.fill(cheapest,Double.POSITIVE_INFINITY);
        int current=0;
        for(int count=1;count<n;count++) {
            cheapest[current]=Double.NaN;
            int next=-1;
            double min=Double.POSITIVE_INFINITY;
            for(int j=0;j<n;j++) {
                if(Double.isNaN(cheapest[j])) continue;
                double w=weight(current,j,price);
                if(w<cheapest[j]) {
                    cheapest[j]=w;
                    parent[j]=current;
                }
                if(cheapest[j]<min) {
                    min=cheapest[j];
                    next=j;
                }
            }
            if(next<0) return Double.POSITIVE_INFINITY;
            current=next;
        }
        for(int leaf=n;leaf<n+2;leaf++) {
            double min=Double.POSITIVE_INFINITY;
            for(int j=0;j<n;j++) {
                double w=weight(leaf,j,price);
                if(w<min) {
                    min=w;
                    parent[leaf]=j;
                }
            }
            if(min==Double.POSITIVE_INFINITY) return min;
        }
        double cost=0;
        int missing=0;
        for(int i=1;i<n+2;i++) {
            int j=parent[i];
            cost+=distance[i][j];
            degree[i]++;
            degree[j]++;
            if(rule[i][j]==REQUIRED) missing-=2;
        }
        for(int i=0;i<n+2;i++) {
            missing+=required[i];
            cost+=price[i]*(degree[i]-2);
        }
        // Required edges that form a cycle cannot all belong to an open tour.
        return missing==0?cost:Double.POSITIVE_INFINITY;
    }

    private int[] readPath() {
        int[] path=new int[n];
        int previous=n,current=parent[n];
        for(int i=0;i<n;i++) {
            path[i]=current;
            int next=current!=0 && parent[current]!=previous?parent[current]:-1;
            if(next<0) for(int j=1;j<n+2;j++) {
                if(j!=previous && parent[j]==current) { next=j; break; }
            }
            previous=current;
            current=next;
        }
        return path;
    }
}
