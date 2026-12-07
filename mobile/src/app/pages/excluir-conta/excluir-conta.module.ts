import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonicModule } from '@ionic/angular/lazy';
import { ExcluirContaPage } from './excluir-conta.page';
import { ExcluirContaPageRoutingModule } from './excluir-conta-routing.module';

@NgModule({
  imports: [CommonModule, IonicModule, ExcluirContaPageRoutingModule],
  declarations: [ExcluirContaPage],
})
export class ExcluirContaPageModule {}
